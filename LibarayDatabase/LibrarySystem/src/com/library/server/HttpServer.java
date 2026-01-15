// com.library.server.HttpServer.java
package com.library.server;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

//简单的HTTP服务器
public class HttpServer {
    private int port;
    private String webRoot;
    private ServerSocket serverSocket;
    private ExecutorService threadPool;
    private volatile boolean isRunning;

    /**
     * 构造函数
     * @param port 端口号
     * @param webRoot 网页文件根目录
     */
    public HttpServer(int port, String webRoot) {
        this.port = port;
        this.webRoot = webRoot;
        this.threadPool = Executors.newFixedThreadPool(10);
        this.isRunning = false;
    }

    //启动服务器
    public void start() {
        try {
            serverSocket = new ServerSocket(port);
            isRunning = true;

            System.out.println("🚀 HTTP服务器启动成功");
            System.out.println("📁 网页根目录: " + new File(webRoot).getAbsolutePath());
            System.out.println("🌐 访问地址: http://localhost:" + port);
            System.out.println("👥 读者端: http://localhost:" + port + "/reader/login.html");
            System.out.println("🏢 前台端: http://localhost:" + port + "/staff/login.html");

            // 接收客户端连接
            while (isRunning) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    threadPool.execute(new RequestHandler(clientSocket, webRoot));
                } catch (IOException e) {
                    if (isRunning) {
                        System.err.println("接受客户端连接时出错: " + e.getMessage());
                    }
                }
            }

        } catch (IOException e) {
            System.err.println("❌ 启动服务器失败: " + e.getMessage());
            System.err.println("可能原因: 端口 " + port + " 已被占用");
        }
    }

    //停止服务器
    public void stop() {
        isRunning = false;
        threadPool.shutdown();

        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
                System.out.println("HTTP服务器已停止");
            } catch (IOException e) {
                System.err.println("关闭服务器时出错: " + e.getMessage());
            }
        }
    }

    //检查服务器是否运行中
    public boolean isRunning() {
        return isRunning;
    }

    //获取服务器端口
    public int getPort() {
        return port;
    }
}