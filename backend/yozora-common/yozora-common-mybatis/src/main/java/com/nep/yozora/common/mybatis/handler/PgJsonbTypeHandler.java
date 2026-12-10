package com.nep.yozora.common.mybatis.handler;

import java.lang.reflect.Field;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;

import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;

/**
 * PostgreSQL JSONB 类型处理器，基于 Jackson 实现对象与 JSONB 字段的双向映射
 */
@MappedJdbcTypes(JdbcType.OTHER)
public class PgJsonbTypeHandler extends Jackson3TypeHandler {

    /**
     * MyBatis-Plus UpdateWrapper#set 专用的 JSONB TypeHandler 映射声明
     */
    public static final String MAPPING = "typeHandler=" + PgJsonbTypeHandler.class.getName();

    /**
     * 按目标类型构造 JSONB 类型处理器
     *
     * @param type 目标 Java 类型
     */
    public PgJsonbTypeHandler(Class<?> type) {
        // 委托父类初始化基础类型映射
        super(type);
    }

    /**
     * 按目标类型与字段元信息构造 JSONB 类型处理器，支持泛型字段解析
     *
     * @param type  目标 Java 类型
     * @param filed 实体字段反射对象
     */
    public PgJsonbTypeHandler(Class<?> type, Field filed) {
        // 委托父类初始化包含泛型信息的字段映射
        super(type, filed);
    }

    /**
     * 将非空 Java 参数序列化为 JSON 字符串并以 OTHER 类型写入预编译语句
     *
     * @param ps        预编译语句对象
     * @param i         参数位置索引
     * @param parameter 待序列化的参数对象
     * @param jdbcType  JDBC 类型
     * @throws SQLException 写入参数失败时抛出
     */
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, Object parameter, JdbcType jdbcType)
            throws SQLException {
        // 序列化为 JSON 字符串并指定 Types.OTHER 以适配 PostgreSQL JSONB 字段
        ps.setObject(i, toJson(parameter), Types.OTHER);
    }
}