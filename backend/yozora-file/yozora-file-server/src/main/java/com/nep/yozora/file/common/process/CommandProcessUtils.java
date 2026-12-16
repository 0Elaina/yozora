package com.nep.yozora.file.common.process;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;

import lombok.extern.slf4j.Slf4j;

/**
 * 外部命令行进程执行工具类
 * 封装子进程启动、超时控制、异步流排空与资源清理逻辑
 */
@Slf4j
public final class CommandProcessUtils {
    private CommandProcessUtils() {
    }

    private static final long KILL_WAIT_SECONDS = 5L;
    private static final long READER_JOIN_MILLIS = 2000L;

    /**
     * 执行外部命令并收集标准输出与受限的标准错误输出
     * 使用虚拟线程异步读取标准输出与错误流以避免进程缓冲区阻塞
     *
     * @param command        待执行的命令及参数列表
     * @param workingDir     子进程工作目录，为空时沿用当前目录
     * @param timeout        命令执行最大超时时间
     * @param maxStderrChars 标准错误输出允许保留的最大字符数
     * @return 包含退出码、标准输出和标准错误输出的执行结果
     */
    public static CommandResult execute(List<String> command, Path workingDir, Duration timeout, int maxStderrChars) {
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        // 指定工作目录
        if (workingDir != null) {
            processBuilder.directory(workingDir.toFile());
        }

        Process process = null;
        try {
            process = processBuilder.start();
            // 立即关闭标准输入流，防止子进程等待输入而挂起
            process.getOutputStream().close();
            ByteArrayOutputStream stdoutBuffer = new ByteArrayOutputStream();
            StringBuilder stderrBuffer = new StringBuilder();
            Process startedProcess = process;

            // 启动虚拟线程异步读取全部标准输出流
            Thread stdoutReader = Thread.ofVirtual()
                    .start(() -> readAllBytes(startedProcess.getInputStream(), stdoutBuffer));

            // 启动虚拟线程异步排空并截取标准错误流
            Thread stderrReader = Thread.ofVirtual().start(() -> readBoundedStream(
                    startedProcess.getErrorStream(),
                    stderrBuffer,
                    maxStderrChars));

            // 等待子进程执行完成及所有输出读取线程结束
            int exitCode = awaitProcess(process, timeout, stdoutReader, stderrReader);

            return CommandResult.builder()
                    .exitCode(exitCode)
                    .stdout(stdoutBuffer.toString(StandardCharsets.UTF_8))
                    .stderr(stderrBuffer.toString().strip())
                    .build();
        } catch (InterruptedException ex) {
            // 中断时强制终止子进程并恢复线程中断状态
            if (process != null) {
                process.destroyForcibly();
            }
            Thread.currentThread().interrupt();
            throw new IllegalStateException("外部命令执行被中断", ex);
        } catch (IOException ex) {
            // 启动或流操作异常时确保销毁已创建的子进程
            if (process != null) {
                process.destroyForcibly();
            }
            throw new IllegalStateException("启动或读取外部命令失败", ex);
        }
    }

    /**
     * 执行外部命令并合并收集末尾指定数量的日志输出
     * 将标准错误重定向到标准输出并通过虚拟线程保留末尾日志
     *
     * @param command        待执行的命令及参数列表
     * @param workingDir     子进程工作目录，为空时沿用当前目录
     * @param timeout        命令执行最大超时时间
     * @param maxLogLines    允许保留的最大末尾日志行数
     * @param maxOutputChars 最终返回日志的最大字符数
     * @return 包含退出码和截断后末尾日志的执行结果
     */
    public static CommandResult executeWithTailLogs(
            List<String> command,
            Path workingDir,
            Duration timeout,
            int maxLogLines,
            int maxOutputChars) {
        // 校验保留日志行数上限
        if (maxLogLines <= 0) {
            throw new IllegalArgumentException("maxLogLines 必须大于 0");
        }

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        // 指定工作目录
        if (workingDir != null) {
            processBuilder.directory(workingDir.toFile());
        }

        // 将标准错误流合并到标准输出流统一读取
        processBuilder.redirectErrorStream(true);

        Process process = null;
        try {
            process = processBuilder.start();
            // 立即关闭标准输入流，防止子进程等待输入而挂起
            process.getOutputStream().close();
            Deque<String> tailLines = new ArrayDeque<>(maxLogLines);
            Process startedProcess = process;

            // 启动虚拟线程异步读取并保留末尾日志行
            Thread logReader = Thread.ofVirtual().start(() -> readTailLines(
                    startedProcess.getInputStream(),
                    tailLines,
                    maxLogLines));

            // 等待子进程执行完成及日志读取线程结束
            int exitCode = awaitProcess(process, timeout, logReader);

            // 拼接末尾日志并按最大字符数从尾部截取
            String joined = String.join("\n", tailLines).strip();
            String tail = joined.length() <= maxOutputChars ? joined
                    : joined.substring(joined.length() - maxOutputChars);

            return CommandResult.builder()
                    .exitCode(exitCode)
                    .stdout("")
                    .stderr(tail)
                    .build();
        } catch (InterruptedException ex) {
            // 中断时强制终止子进程并恢复线程中断状态
            if (process != null) {
                process.destroyForcibly();
            }
            Thread.currentThread().interrupt();
            throw new IllegalStateException("外部命令执行被中断", ex);
        } catch (IOException ex) {
            // 启动或流操作异常时确保销毁已创建的子进程
            if (process != null) {
                process.destroyForcibly();
            }
            throw new IllegalStateException("启动或读取外部命令失败", ex);
        }
    }

    /**
     * 等待子进程在指定超时时间内执行完成
     * 超时后强制终止进程、关闭输出流并等待所有读取线程结束
     *
     * @param process       目标子进程
     * @param timeout       最大等待超时时间
     * @param readerThreads 读取子进程输出流的线程集合
     * @return 子进程退出码
     */
    private static int awaitProcess(Process process, Duration timeout, Thread... readerThreads)
            throws InterruptedException {
        // 等待子进程在超时时间内结束
        boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
        if (!finished) {
            // 超时未结束则强制销毁进程并关闭输出流以唤醒阻塞的读取线程
            process.destroyForcibly();
            process.waitFor(KILL_WAIT_SECONDS, TimeUnit.SECONDS);
            closeQuietly(process.getInputStream());
            closeQuietly(process.getErrorStream());

            for (Thread readerThread : readerThreads) {
                readerThread.join(READER_JOIN_MILLIS);
            }
            throw new IllegalStateException("外部命令执行超时: timeout=" + timeout);
        }
        // 等待所有读取线程处理完剩余输出
        for (Thread readerThread : readerThreads) {
            readerThread.join(READER_JOIN_MILLIS);
        }
        return process.exitValue();
    }

    /**
     * 读取输入流内容并按最大字符数限制写入缓冲区
     * 达到字符上限后仍继续排空流以防止子进程阻塞
     *
     * @param stream   目标输入流
     * @param buffer   用于存放读取结果的缓冲区
     * @param maxChars 允许写入的最大字符数
     */
    private static void readBoundedStream(InputStream stream, StringBuilder buffer, int maxChars) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            // 持续读取流内容直到结束
            while ((line = reader.readLine()) != null) {
                // 未达到最大字符上限时才写入缓冲区
                if (buffer.length() < maxChars) {
                    if (buffer.length() > 0) {
                        buffer.append('\n');
                    }
                    // 计算剩余容量并按需截断当前行
                    int remaining = maxChars - buffer.length();
                    buffer.append(line.length() <= remaining ? line : line.substring(0, remaining));
                }
            }
        } catch (IOException ex) {
            // 流关闭或读取异常时仅记录调试日志
            log.debug("读取子进程错误流结束", ex);
        }
    }

    /**
     * 读取输入流并仅保留末尾指定数量的日志行
     * 通过双端队列实现滑动窗口以控制内存占用
     *
     * @param stream      子进程输出流
     * @param tailLines   用于存放末尾日志行的双端队列
     * @param maxLogLines 允许保留的最大日志行数
     */
    private static void readTailLines(InputStream stream, Deque<String> tailLines, int maxLogLines) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            // 逐行读取流内容直到结束
            while ((line = reader.readLine()) != null) {
                // 队列达到上限时移除最早的一行
                if (tailLines.size() >= maxLogLines) {
                    tailLines.removeFirst();
                }
                // 将当前行追加到队列末尾
                tailLines.addLast(line);
            }
        } catch (IOException ex) {
            // 流关闭或读取异常时仅记录调试日志
            log.debug("读取子进程输出流结束", ex);
        }
    }

    /**
     * 将输入流中的全部字节读取并写入目标字节输出流
     * 读取结束或流关闭时自动释放资源
     *
     * @param stream 子进程标准输出流
     * @param target 用于接收字节数据的目标输出流
     */
    private static void readAllBytes(InputStream stream, ByteArrayOutputStream target) {
        try (InputStream input = stream) {
            // 将输入流数据全部传输至目标缓冲区
            input.transferTo(target);
        } catch (IOException ex) {
            // 流关闭或读取异常时仅记录调试日志
            log.debug("读取子进程标准输出流结束", ex);
        }
    }

    /**
     * 静默关闭输入流并忽略关闭过程中的异常
     *
     * @param stream 待关闭的输入流
     */
    private static void closeQuietly(InputStream stream) {
        if (stream == null) {
            return;
        }
        try {
            stream.close();
        } catch (IOException ex) {
            // 关闭失败时仅记录调试日志，不中断主流程
            log.debug("关闭子进程输出流失败", ex);
        }
    }

}