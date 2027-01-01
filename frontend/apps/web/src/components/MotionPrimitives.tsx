import { AnimatePresence, motion, type Transition } from "motion/react";
import type { ReactNode } from "react";

/** 全站统一的丝滑缓动曲线与灵动弹簧参数 */
export const YOZORA_EASE = [0.22, 1, 0.36, 1] as const;

export const YOZORA_SPRING: Transition = {
  type: "spring",
  stiffness: 380,
  damping: 28,
  mass: 0.9,
};

export const YOZORA_TAB_SPRING: Transition = {
  type: "spring",
  stiffness: 460,
  damping: 34,
};

const staggerContainerVariants = {
  hidden: { opacity: 0 },
  visible: {
    opacity: 1,
    transition: {
      staggerChildren: 0.032,
      delayChildren: 0.02,
    },
  },
};

const staggerItemVariants = {
  hidden: { opacity: 0, y: 12, scale: 0.985 },
  visible: {
    opacity: 1,
    y: 0,
    scale: 1,
    transition: {
      duration: 0.34,
      ease: YOZORA_EASE,
    },
  },
};

export interface PageRevealProps {
  children: ReactNode;
  className?: string;
  delay?: number;
}

/** 页面与核心区块入场渐显（轻快微浮，不抢内容焦点） */
export function PageReveal({
  children,
  className,
  delay = 0,
}: PageRevealProps) {
  return (
    <motion.div
      initial={{ opacity: 0, y: 12 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.36, delay, ease: YOZORA_EASE }}
      className={className}
    >
      {children}
    </motion.div>
  );
}

export interface StaggerGridProps {
  children: ReactNode;
  className?: string;
}

/** 海报墙 / 选集格 / 榜单的轻交错入场网格容器 */
export function StaggerGrid({ children, className }: StaggerGridProps) {
  return (
    <motion.div
      variants={staggerContainerVariants}
      initial="hidden"
      animate="visible"
      className={className}
    >
      {children}
    </motion.div>
  );
}

export interface StaggerItemProps {
  children: ReactNode;
  className?: string;
}

/** 搭配 StaggerGrid 使用的单体入场包装 */
export function StaggerItem({ children, className }: StaggerItemProps) {
  return (
    <motion.div variants={staggerItemVariants} className={className}>
      {children}
    </motion.div>
  );
}

export interface TabPanelTransitionProps {
  transitionKey: string;
  children: ReactNode;
  className?: string;
}

/** Tab / 分组 / 星期切换时的丝滑淡入微位移容器 */
export function TabPanelTransition({
  transitionKey,
  children,
  className,
}: TabPanelTransitionProps) {
  return (
    <AnimatePresence mode="wait" initial={false}>
      <motion.div
        key={transitionKey}
        initial={{ opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        exit={{ opacity: 0, y: -6 }}
        transition={{ duration: 0.22, ease: YOZORA_EASE }}
        className={className}
      >
        {children}
      </motion.div>
    </AnimatePresence>
  );
}
