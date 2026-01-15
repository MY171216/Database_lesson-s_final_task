// TestJDBC.java - 直接测试
package com.library;

import java.sql.*;

public class TestJDBC {
    public static void main(String[] args) {
        String url = "jdbc:mysql://localhost:3306/mysql?serverTimezone=Asia/Shanghai";
        String user = "root";
        String password = "123456";

        System.out.println("测试JDBC连接...");

        try {
            // 1. 尝试直接加载驱动
            Class.forName("com.mysql.cj.jdbc.Driver");
            System.out.println("✅ 驱动类加载成功");

            // 2. 尝试连接
            Connection conn = DriverManager.getConnection(url, user, password);
            System.out.println("✅ 数据库连接成功");

            // 3. 显示数据库版本
            System.out.println("MySQL版本: " + conn.getMetaData().getDatabaseProductVersion());

            conn.close();

        } catch (ClassNotFoundException e) {
            System.err.println("❌ 找不到驱动类: " + e.getMessage());
            System.err.println("请确保mysql-connector-j-8.2.0.jar在类路径中");

        } catch (SQLException e) {
            System.err.println("❌ 数据库连接失败: " + e.getMessage());
            System.err.println("URL: " + url);
            System.err.println("User: " + user);
        }
    }
}