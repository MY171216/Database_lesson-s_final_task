// com.library.dao.DBUtil.java
package com.library.dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;


 //数据库连接工具类
public class DBUtil {
    // 使用你的数据库连接信息
    private static final String URL = "jdbc:mysql://localhost:3306/library_db?serverTimezone=Asia/Shanghai&useUnicode=true&characterEncoding=UTF-8";
    private static final String USER = "root";
    private static final String PASSWORD = "123456";

    // 静态初始化块，加载驱动（虽然可能已经自动加载了）
    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            System.out.println("✅ MySQL驱动加载成功");
        } catch (ClassNotFoundException e) {
            System.err.println("❌ MySQL驱动加载失败: " + e.getMessage());
        }
    }

    //获取数据库连接
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    //测试数据库连接
    public static void testConnection() {
        System.out.println("正在测试数据库连接...");
        System.out.println("URL: " + URL);

        try (Connection conn = getConnection()) {
            if (conn != null && !conn.isClosed()) {
                System.out.println("✅ 数据库连接成功！");

                // 检查library_db是否存在
                String currentDB = conn.getCatalog();
                System.out.println("当前数据库: " + currentDB);

                if (!"library_db".equals(currentDB)) {
                    System.err.println("⚠️  警告：当前数据库不是library_db，请运行SQL文件创建数据库");
                }
            }
        } catch (SQLException e) {
            System.err.println("❌ 数据库连接失败: " + e.getMessage());
            System.err.println("可能原因：");
            System.err.println("1. library_db数据库不存在");
            System.err.println("2. MySQL服务未启动");
            System.err.println("3. 用户名密码错误");
        }
    }

    //安全关闭连接
    public static void close(Connection conn) {
        if (conn != null) {
            try {
                conn.close();
            } catch (SQLException e) {
                System.err.println("关闭连接时出错: " + e.getMessage());
            }
        }
    }

    //测试与特定数据库的连接
    public static void testLibraryDB() {
        try (Connection conn = getConnection()) {
            System.out.println("✅ library_db数据库连接成功");

            // 简单查询测试
            var stmt = conn.createStatement();
            var rs = stmt.executeQuery("SELECT 'Hello Library DB' as test");
            if (rs.next()) {
                System.out.println("测试查询: " + rs.getString("test"));
            }

        } catch (SQLException e) {
            System.err.println("❌ 无法连接到library_db: " + e.getMessage());
            System.err.println("请运行你的SQL文件创建数据库和表结构");
        }
    }
}