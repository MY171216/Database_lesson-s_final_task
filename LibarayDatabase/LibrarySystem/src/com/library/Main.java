// Main.java
package com.library;

import com.library.dao.DBUtil;
import com.library.server.HttpServer;

public class Main {
    public static void main(String[] args) {
        System.out.println("=== 图书馆管理系统启动 ===");
        System.out.println("JDK版本: " + System.getProperty("java.version"));

        // 1. 测试数据库连接
        System.out.println("\n--- 数据库测试 ---");
        DBUtil.testConnection();
        DBUtil.testLibraryDB();

        // 2. 启动HTTP服务器
        System.out.println("\n--- 启动HTTP服务器 ---");

        int port = 8080;
        String webRoot = "web"; // 网页文件目录

        // 检查web目录是否存在
        java.io.File webDir = new java.io.File(webRoot);
        if (!webDir.exists()) {
            System.out.println("创建web目录: " + webDir.getAbsolutePath());
            webDir.mkdir();
        }

        HttpServer server = new HttpServer(port, webRoot);

        // 添加关闭钩子，确保服务器正确关闭
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n正在关闭服务器...");
            server.stop();
        }));

        // 启动服务器（会阻塞在这里）
        server.start();
    }
}