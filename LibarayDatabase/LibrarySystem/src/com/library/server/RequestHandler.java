// com.library.server.RequestHandler.java
package com.library.server;

import java.io.*;
import java.net.Socket;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.sql.Connection;
import java.sql.SQLException;
import com.library.dao.StoredProcedureDAO;

//处理HTTP请求
public class RequestHandler implements Runnable {
    private Socket clientSocket;
    private String webRoot;

    public RequestHandler(Socket socket, String webRoot) {
        this.clientSocket = socket;
        this.webRoot = webRoot;
    }

    @Override
    public void run() {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
             OutputStream out = clientSocket.getOutputStream()) {

            String requestLine = in.readLine();
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }

            System.out.println("📨 请求: " + requestLine);

            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                sendError(out, 400, "Bad Request");
                return;
            }

            String method = parts[0];
            String path = parts[1];

            // 处理不同的HTTP方法
            if (method.equals("GET") || method.equals("POST") || method.equals("OPTIONS")) {
                // API请求直接处理
                if (path.startsWith("/api/")) {
                    handleApiRequest(path, method, in, out);
                    return;
                }

                // 静态文件请求
                if (method.equals("GET")) {
                    handleGetRequest(path, out);
                } else if (method.equals("POST")) {
                    sendError(out, 405, "Method Not Allowed for static files");
                } else if (method.equals("OPTIONS")) {
                    // 静态文件的OPTIONS请求
                    String header = "HTTP/1.1 200 OK\r\n" +
                            "Access-Control-Allow-Origin: *\r\n" +
                            "Access-Control-Allow-Methods: GET, OPTIONS\r\n" +
                            "Content-Length: 0\r\n\r\n";
                    out.write(header.getBytes());
                }
            } else {
                sendError(out, 405, "Method Not Allowed");
            }

        } catch (IOException e) {
            System.err.println("处理请求时出错: " + e.getMessage());
        }
    }

    //处理GET请求（静态文件）
    private void handleGetRequest(String path, OutputStream out) throws IOException {
        if (path.equals("/")) {
            path = "/index.html";
        }

        handleStaticFile(path, out);
    }

    //处理静态文件请求
    private void handleStaticFile(String path, OutputStream out) throws IOException {
        // 构建文件路径
        String filePath = webRoot + path;
        File file = new File(filePath);

        if (file.exists() && file.isFile()) {
            // 读取文件内容
            byte[] content = Files.readAllBytes(file.toPath());

            // 根据文件扩展名设置Content-Type
            String contentType = getContentType(file.getName());

            // 发送响应
            String header = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: " + contentType + "; charset=UTF-8\r\n" +
                    "Content-Length: " + content.length + "\r\n" +
                    "Connection: close\r\n\r\n";

            out.write(header.getBytes());
            out.write(content);

            System.out.println("✅ 发送文件: " + path + " (" + content.length + " bytes)");

        } else {
            // 文件不存在
            sendError(out, 404, "File Not Found: " + path);
        }
    }

    //处理API请求
    private void handleApiRequest(String path, String method, BufferedReader in, OutputStream out) throws IOException {
        // 处理OPTIONS预检请求（CORS）

        // 添加调试信息 - 放在方法的最开始
        System.out.println("======= 处理API请求 =======");
        System.out.println("原始路径: [" + path + "]");
        System.out.println("请求方法: " + method);

        if (method.equals("OPTIONS")) {
            String header = "HTTP/1.1 200 OK\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                    "Access-Control-Allow-Headers: Content-Type\r\n" +
                    "Content-Length: 0\r\n\r\n";
            out.write(header.getBytes());
            return;
        }

        // 去掉查询参数，只保留路径部分
        String apiPath = path;
        if (path.contains("?")) {
            apiPath = path.substring(0, path.indexOf("?"));
        }

        String response = "";

        try {
            // 解析请求体（如果是POST）
            String requestBody = "";
            if (method.equals("POST")) {
                // 读取头部信息
                int contentLength = 0;
                String line;
                while ((line = in.readLine()) != null && !line.isEmpty()) {
                    if (line.toLowerCase().startsWith("content-length:")) {
                        contentLength = Integer.parseInt(line.substring(15).trim());
                    }
                }

                // 读取请求体
                if (contentLength > 0) {
                    char[] bodyChars = new char[contentLength];
                    int bytesRead = 0;
                    while (bytesRead < contentLength) {
                        int ch = in.read();
                        if (ch == -1) break;
                        bodyChars[bytesRead++] = (char) ch;
                    }
                    requestBody = new String(bodyChars, 0, bytesRead);
                }
            }

            System.out.println("API请求: path=" + apiPath + ", fullPath=" + path + ", method=" + method + ", body=" + requestBody);

            // 根据路径处理不同的API
            if (apiPath.equals("/api/reader/login")) {
                if (method.equals("POST")) {
                    response = handleReaderLogin(requestBody);
                } else {
                    response = "{\"error\":\"方法不允许:" + method + "\"}";
                }
            } else if (apiPath.equals("/api/staff/login")) {
                if (method.equals("POST")) {
                    response = handleStaffLogin(requestBody);
                } else {
                    response = "{\"error\":\"方法不允许:" + method + "\"}";
                }
            } else if (apiPath.startsWith("/api/reader/info")) {
                if (method.equals("GET")) {
                    response = handleReaderInfo(path);
                } else {
                    response = "{\"error\":\"方法不允许:" + method + "\"}";
                }
            } else if (apiPath.equals("/api/reader/profile") && method.equals("GET")) {
                response = handleReaderProfile(path);
            } else if (apiPath.equals("/api/reader/update") && method.equals("POST")) {
                response = handleReaderUpdate(requestBody);
            } else if (apiPath.equals("/api/reader/reservations") && method.equals("GET")) {
                response = handleReaderReservations(path);
            } else if (apiPath.equals("/api/reader/cancel-reservation") && method.equals("POST")) {
                response = handleCancelReservation(requestBody);
            } else if (apiPath.equals("/api/reader/borrow-records") && method.equals("GET")) {
                response = handleReaderBorrowRecords(path);
            } else if (apiPath.equals("/api/reader/renew-book") && method.equals("POST")) {
                response = handleRenewBook(requestBody);
            } else if (apiPath.equals("/api/reader/report-lost") && method.equals("POST")) {
                response = handleReportLost(requestBody);
            } else if (apiPath.equals("/api/reader/fines") && method.equals("GET")) {
                response = handleReaderFines(path);
            } else if (apiPath.equals("/api/reader/search-books") && method.equals("GET")) {
                response = handleSearchBooks(path);  // 传入完整路径（包含参数）
            } else if (apiPath.equals("/api/test")) {
                response = "{\"status\":\"ok\",\"message\":\"API测试成功\"}";
            } else if (apiPath.equals("/api/status")) {
                response = "{\"server\":\"running\",\"database\":\"connected\",\"version\":\"1.0\"}";
            } else if (apiPath.equals("/api/staff/borrow-with-reservation") && method.equals("POST")) {
                response = handleBorrowWithReservation(requestBody);
            } else if (apiPath.equals("/api/staff/borrow-with-reservation") && method.equals("GET")) {
                // 临时支持GET请求用于调试
                System.out.println("收到GET请求到 /api/staff/borrow-with-reservation");
                response = "{\"error\":\"请使用POST方法\"}";
            } else if (apiPath.equals("/api/staff/borrow-without-reservation") && method.equals("POST")) {
                response = handleBorrowWithoutReservation(requestBody);
            } else if (apiPath.equals("/api/staff/offline-renew") && method.equals("POST")) {
                response = handleOfflineRenew(requestBody);
            } else if (apiPath.equals("/api/staff/pay-fine") && method.equals("POST")) {
                response = handlePayFine(requestBody);
            } else if (apiPath.equals("/api/staff/process-return") && method.equals("POST")) {
                response = handleProcessReturn(requestBody);
            } else if (apiPath.equals("/api/staff/daily-batch") && method.equals("POST")) {
                response = handleDailyBatch();
            } else if (apiPath.equals("/api/reader/reserve-book") && method.equals("POST")) {
                response = handleReserveBook(requestBody);
            } else if (apiPath.startsWith("/api/staff/statistics") && method.equals("GET")) {
                response = handleStatistics(path);
            } else if (apiPath.equals("/api/reader/register") && method.equals("POST")) {
                response = handleReaderRegister(requestBody);
            } else if (apiPath.equals("/api/staff/test-reservation") && method.equals("GET")) {
                response = handleTestReservation(path);
            } else {
                response = "{\"error\":\"API路径不存在:" + apiPath + "\"}";
            }

        } catch (Exception e) {
            response = "{\"error\":\"服务器内部错误:" + e.getMessage() + "\"}";
            System.err.println("API处理错误: " + e.getMessage());
        }

        // 发送响应
        try {
            byte[] responseBytes = response.getBytes("UTF-8");
            String header = "HTTP/1.1 200 OK\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Content-Type: application/json; charset=UTF-8\r\n" +
                    "Content-Length: " + responseBytes.length + "\r\n" +
                    "Connection: close\r\n\r\n";

            out.write(header.getBytes());
            out.write(responseBytes);

            System.out.println("API响应发送完成，长度: " + responseBytes.length + " 字节");

        } catch (UnsupportedEncodingException e) {
            // 如果UTF-8失败，用默认编码
            String header = "HTTP/1.1 200 OK\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Content-Type: application/json\r\n" +
                    "Content-Length: " + response.length() + "\r\n" +
                    "Connection: close\r\n\r\n";

            out.write(header.getBytes());
            out.write(response.getBytes());
        }
    }

    //处理读者登录API
    private String handleReaderLogin(String requestBody) {
        try {
            String phone = extractValue(requestBody, "phone");
            String password = extractValue(requestBody, "password");

            System.out.println("读者登录尝试: phone=" + phone + ", password=" + password);

            // 调用真实的服务层验证
            com.library.model.Reader reader = com.library.service.ReaderService.login(phone, password);

            if (reader != null) {
                return String.format("{\"success\":true,\"message\":\"登录成功\",\"readerId\":%d,\"readerName\":\"%s\",\"readerType\":\"%s\"}",
                        reader.getRdId(), escapeJson(reader.getRdName()), escapeJson(reader.getRdType()));
            } else {
                return "{\"success\":false,\"message\":\"手机号或密码错误\"}";
            }

        } catch (Exception e) {
            return "{\"success\":false,\"message\":\"登录失败:" + e.getMessage() + "\"}";
        }
    }

    //处理前台登录API
    private String handleStaffLogin(String requestBody) {
        try {
            String username = extractValue(requestBody, "username");
            String password = extractValue(requestBody, "password");

            System.out.println("前台登录尝试: username=" + username + ", password=" + password);

            // 调用真实的服务层验证
            if (validateStaffLogin(username, password)) {
                // 获取员工信息
                List<Map<String, Object>> staffInfo = com.library.dao.StoredProcedureDAO.executeQuery(
                        "SELECT st_id, st_name FROM Staff WHERE st_id = ?",
                        Integer.parseInt(username.substring(6)) // 从staff001中提取数字部分
                );

                if (!staffInfo.isEmpty()) {
                    Map<String, Object> staff = staffInfo.get(0);
                    return String.format("{\"success\":true,\"message\":\"登录成功\",\"staffId\":%d,\"staffName\":\"%s\"}",
                            Integer.parseInt(staff.get("st_id").toString()),
                            escapeJson(staff.get("st_name").toString()));
                }
            }

            return "{\"success\":false,\"message\":\"账号或密码错误\"}";

        } catch (Exception e) {
            return "{\"success\":false,\"message\":\"登录失败:" + e.getMessage() + "\"}";
        }
    }

    //验证员工登录
    private boolean validateStaffLogin(String username, String password) throws Exception {
        List<Map<String, Object>> result = com.library.dao.StoredProcedureDAO.executeQuery(
                "SELECT u.password FROM User u WHERE u.login_id = ? AND u.user_type = 'staff'",
                username
        );

        if (!result.isEmpty()) {
            String dbPassword = result.get(0).get("password").toString();
            return dbPassword.equals(password);
        }
        return false;
    }

    //处理读者信息查询API（旧版，兼容）
    private String handleReaderInfo(String path) {
        try {
            System.out.println("处理读者信息请求: " + path);
            return "{\"success\":true,\"rdId\":1,\"rdName\":\"张三\",\"rdType\":\"student\",\"state\":\"正常\",\"phone\":\"13800138001\",\"email\":\"zhangsan@email.com\",\"borrowCount\":3,\"maxBorrowLimit\":15,\"registerDate\":\"2024-01-15\",\"expiryDate\":\"2029-01-15\",\"penaltyAmount\":0.00}";
        } catch (Exception e) {
            return "{\"error\":\"查询失败:" + e.getMessage() + "\"}";
        }
    }

    //处理读者个人信息API（新版，连接数据库）
    private String handleReaderProfile(String path) {
        try {
            // 从查询参数获取readerId
            String query = path.contains("?") ? path.substring(path.indexOf('?') + 1) : "";
            String readerIdStr = extractQueryParam(query, "readerId");

            if (readerIdStr == null) {
                return "{\"success\":false,\"message\":\"缺少读者ID\"}";
            }

            int readerId = Integer.parseInt(readerIdStr);

            // 调用服务层获取读者信息
            com.library.model.Reader reader = com.library.service.ReaderService.getReaderInfo(readerId);

            if (reader != null) {
                // 格式化日期
                String registerDate = reader.getRegisterDate() != null ?
                        new java.text.SimpleDateFormat("yyyy-MM-dd").format(reader.getRegisterDate()) : "";
                String expiryDate = reader.getExpiryDate() != null ?
                        new java.text.SimpleDateFormat("yyyy-MM-dd").format(reader.getExpiryDate()) : "";

                return String.format("{" +
                                "\"success\":true," +
                                "\"rdId\":%d," +
                                "\"rdName\":\"%s\"," +
                                "\"rdType\":\"%s\"," +
                                "\"state\":\"%s\"," +
                                "\"phone\":\"%s\"," +
                                "\"email\":\"%s\"," +
                                "\"borrowCount\":%d," +
                                "\"maxBorrowLimit\":%d," +
                                "\"registerDate\":\"%s\"," +
                                "\"expiryDate\":\"%s\"," +
                                "\"penaltyAmount\":%.2f" +
                                "}",
                        reader.getRdId(),
                        escapeJson(reader.getRdName()),
                        escapeJson(reader.getRdType()),
                        escapeJson(reader.getState()),
                        escapeJson(reader.getPhone()),
                        escapeJson(reader.getEmail()),
                        reader.getBorrowCount(),
                        reader.getMaxBorrowLimit(),
                        registerDate,
                        expiryDate,
                        reader.getPenaltyAmount());
            } else {
                return "{\"success\":false,\"message\":\"读者不存在\"}";
            }

        } catch (Exception e) {
            return "{\"success\":false,\"message\":\"获取信息失败:" + e.getMessage() + "\"}";
        }
    }

    //处理读者信息更新
    private String handleReaderUpdate(String requestBody) {
        try {
            String name = extractValue(requestBody, "name");
            String email = extractValue(requestBody, "email");
            String readerIdStr = extractValue(requestBody, "readerId");

            if (readerIdStr == null) {
                return "{\"success\":false,\"message\":\"缺少读者ID\"}";
            }

            int readerId = Integer.parseInt(readerIdStr);

            if (name == null || email == null) {
                return "{\"success\":false,\"message\":\"姓名和邮箱不能为空\"}";
            }

            // 更新读者信息
            int rows = com.library.dao.StoredProcedureDAO.executeUpdate(
                    "UPDATE Reader SET rd_name = ?, email = ? WHERE rd_id = ?",
                    name, email, readerId
            );

            if (rows > 0) {
                return "{\"success\":true,\"message\":\"信息更新成功\"}";
            } else {
                return "{\"success\":false,\"message\":\"更新失败，读者不存在\"}";
            }

        } catch (Exception e) {
            return "{\"success\":false,\"message\":\"更新失败:" + e.getMessage() + "\"}";
        }
    }

    //处理读者预约记录（真实数据库版本）- 修复版
    private String handleReaderReservations(String path) {
        try {
            // 从查询参数获取readerId
            String query = path.contains("?") ? path.substring(path.indexOf('?') + 1) : "";
            String readerIdStr = extractQueryParam(query, "readerId");

            if (readerIdStr == null) {
                return "{\"success\":false,\"message\":\"缺少读者ID\"}";
            }

            int readerId = Integer.parseInt(readerIdStr);

            System.out.println("获取读者ID " + readerId + " 的预约记录");

            // 查询预约记录 - 这里只保留一次定义！
            List<Map<String, Object>> reservations = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT r.r_id, b.b_name, r.reserve_date, r.expire_date, r.r_state " +
                            "FROM Reservation r " +
                            "JOIN Book b ON r.b_id = b.b_id " +
                            "WHERE r.rd_id = ? " +
                            "ORDER BY r.reserve_date DESC",
                    readerId
            );

            System.out.println("查询到预约记录数量: " + reservations.size());

            StringBuilder json = new StringBuilder();
            json.append("{\"success\":true,\"reservations\":[");

            for (int i = 0; i < reservations.size(); i++) {
                Map<String, Object> res = reservations.get(i);

                // 调试：打印每条记录
                System.out.println("预约记录 " + i + ": " + res);

                // 确保所有字段都有值
                String rState = res.get("r_state") != null ?
                        res.get("r_state").toString() : "未知";
                String bName = res.get("b_name") != null ?
                        res.get("b_name").toString() : "未知图书";
                String reserveDate = res.get("reserve_date") != null ?
                        formatDate(res.get("reserve_date")) : "";
                String expireDate = res.get("expire_date") != null ?
                        formatDate(res.get("expire_date")) : "";

                json.append(String.format(
                        "{\"r_id\":%d,\"b_name\":\"%s\",\"reserve_date\":\"%s\",\"expire_date\":\"%s\",\"r_state\":\"%s\"}",
                        res.get("r_id") != null ? Integer.parseInt(res.get("r_id").toString()) : 0,
                        escapeJson(bName),
                        reserveDate,
                        expireDate,
                        escapeJson(rState)
                ));

                if (i < reservations.size() - 1) {
                    json.append(",");
                }
            }

            json.append("]}");

            System.out.println("返回JSON: " + json.toString().substring(0, Math.min(200, json.length())) + "...");

            return json.toString();

        } catch (Exception e) {
            System.err.println("获取预约记录失败: " + e.getMessage());
            e.printStackTrace();
            return String.format("{\"success\":false,\"message\":\"获取预约记录失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    //格式化日期
    private String formatDate(Object dateObj) {
        if (dateObj == null) return "";

        try {
            if (dateObj instanceof java.sql.Date) {
                return dateObj.toString();
            } else if (dateObj instanceof java.sql.Timestamp) {
                java.sql.Timestamp ts = (java.sql.Timestamp) dateObj;
                return new java.text.SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date(ts.getTime()));
            } else {
                String dateStr = dateObj.toString();
                // 尝试解析常见的日期格式
                if (dateStr.length() >= 10) {
                    return dateStr.substring(0, 10);
                }
                return dateStr;
            }
        } catch (Exception e) {
            return dateObj.toString();
        }
    }

    //处理取消预约
    private String handleCancelReservation(String requestBody) {
        try {
            String reservationId = extractValue(requestBody, "reservationId");
            String reason = extractValue(requestBody, "reason");
            String readerIdStr = extractValue(requestBody, "readerId");

            if (readerIdStr == null || reservationId == null) {
                return "{\"success\":false,\"message\":\"参数不能为空\"}";
            }

            int readerId = Integer.parseInt(readerIdStr);
            int resId = Integer.parseInt(reservationId);

            System.out.println("取消预约: reservationId=" + reservationId +
                    ", readerId=" + readerId +
                    ", reason=" + reason);

            // 调用存储过程 CancelReservation
            Map<String, Object> result = StoredProcedureDAO.executeProcedureWithResult(
                    "CancelReservation",
                    resId,           // 预约ID
                    readerId,        // 读者ID
                    reason != null ? reason : "读者主动取消"  // 取消原因
            );

            System.out.println("取消预约存储过程结果: " + result);

            if (result != null && result.containsKey("result")) {
                String resultMsg = result.get("result").toString();
                if (resultMsg.contains("成功")) {
                    return "{\"success\":true,\"message\":\"预约取消成功\"}";
                } else {
                    return "{\"success\":false,\"message\":\"" + resultMsg + "\"}";
                }
            } else {
                // 如果存储过程返回空，尝试直接更新
                System.out.println("存储过程返回空，尝试直接更新...");

                int rows = StoredProcedureDAO.executeUpdate(
                        "UPDATE Reservation r " +
                                "JOIN BookCopy bc ON r.bc_id = bc.bc_id " +
                                "JOIN Book b ON r.b_id = b.b_id " +
                                "SET r.r_state = '已取消', " +
                                "    r.cancel_reason = ?, " +
                                "    bc.bc_state = '在馆', " +
                                "    bc.status_detail = '正常', " +
                                "    b.accessible_number = b.accessible_number + 1 " +
                                "WHERE r.r_id = ? " +
                                "  AND r.rd_id = ? " +
                                "  AND r.r_state = '待取书'",
                        reason != null ? reason : "读者主动取消",
                        resId,
                        readerId
                );

                if (rows > 0) {
                    System.out.println("直接更新成功，影响行数: " + rows);
                    return "{\"success\":true,\"message\":\"预约取消成功\"}";
                } else {
                    System.out.println("直接更新失败，没有找到符合条件的预约记录");
                    return "{\"success\":false,\"message\":\"取消失败，预约不存在或您没有权限\"}";
                }
            }

        } catch (Exception e) {
            System.err.println("取消预约失败: " + e.getMessage());
            e.printStackTrace();
            return "{\"success\":false,\"message\":\"取消预约失败:" + e.getMessage() + "\"}";
        }
    }

    //处理读者借书记录
    private String handleReaderBorrowRecords(String path) {
        try {
            // 从查询参数获取readerId
            String query = path.contains("?") ? path.substring(path.indexOf('?') + 1) : "";
            String readerIdStr = extractQueryParam(query, "readerId");

            if (readerIdStr == null) {
                return "{\"success\":false,\"message\":\"缺少读者ID\"}";
            }

            int readerId = Integer.parseInt(readerIdStr);

            // 查询借阅记录
            List<Map<String, Object>> records = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT br.br_id, b.b_name, br.borrow_date, br.due_date, br.actual_return_date, " +
                            "br.renew_count, br.br_state " +
                            "FROM BorrowRecord br " +
                            "JOIN Book b ON br.b_id = b.b_id " +
                            "WHERE br.rd_id = ? " +
                            "ORDER BY br.borrow_date DESC",
                    readerId
            );

            StringBuilder json = new StringBuilder();
            json.append("{\"success\":true,\"borrowRecords\":[");

            for (int i = 0; i < records.size(); i++) {
                Map<String, Object> record = records.get(i);
                String actualReturn = record.get("actual_return_date") != null ?
                        record.get("actual_return_date").toString() : "-";

                json.append(String.format(
                        "{\"br_id\":%d,\"b_name\":\"%s\",\"borrow_date\":\"%s\",\"due_date\":\"%s\"," +
                                "\"actual_return_date\":\"%s\",\"renew_count\":%d,\"br_state\":\"%s\"}",
                        Integer.parseInt(record.get("br_id").toString()),
                        escapeJson(record.get("b_name").toString()),
                        record.get("borrow_date").toString(),
                        record.get("due_date").toString(),
                        actualReturn,
                        Integer.parseInt(record.get("renew_count").toString()),
                        escapeJson(record.get("br_state").toString())
                ));

                if (i < records.size() - 1) {
                    json.append(",");
                }
            }

            json.append("]}");
            return json.toString();

        } catch (Exception e) {
            return String.format("{\"success\":false,\"message\":\"获取借书记录失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    //处理续借图书
    private String handleRenewBook(String requestBody) {
        try {
            String borrowId = extractValue(requestBody, "borrowId");
            String days = extractValue(requestBody, "days");
            String readerIdStr = extractValue(requestBody, "readerId");

            if (readerIdStr == null || borrowId == null || days == null) {
                return "{\"success\":false,\"message\":\"参数不能为空\"}";
            }

            int readerId = Integer.parseInt(readerIdStr);

            // 调用存储过程
            Map<String, Object> result = com.library.dao.StoredProcedureDAO.executeProcedureWithResult(
                    "OnlineRenewBook",
                    Integer.parseInt(borrowId),
                    readerId,
                    Integer.parseInt(days)
            );

            if (result != null) {
                return String.format("{\"success\":true,\"message\":\"%s\",\"new_due_date\":\"%s\"}",
                        result.get("result").toString(),
                        result.get("new_due_date").toString());
            } else {
                return "{\"success\":true,\"message\":\"续借成功\"}";
            }

        } catch (Exception e) {
            return String.format("{\"success\":false,\"message\":\"续借失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    //处理报告图书丢失
    private String handleReportLost(String requestBody) {
        try {
            String borrowId = extractValue(requestBody, "borrowId");
            String description = extractValue(requestBody, "description");
            String readerIdStr = extractValue(requestBody, "readerId");

            if (readerIdStr == null || borrowId == null) {
                return "{\"success\":false,\"message\":\"参数不能为空\"}";
            }

            int readerId = Integer.parseInt(readerIdStr);

            // 调用存储过程
            Map<String, Object> result = com.library.dao.StoredProcedureDAO.executeProcedureWithResult(
                    "ReportBookLost",
                    Integer.parseInt(borrowId),
                    readerId,
                    description != null ? description : "读者报告丢失"
            );

            if (result != null) {
                return String.format("{\"success\":true,\"message\":\"%s\",\"total_amount\":%.2f,\"payment_deadline\":\"%s\"}",
                        result.get("result").toString(),
                        Double.parseDouble(result.get("total_amount").toString()),
                        result.get("payment_deadline").toString());
            } else {
                return "{\"success\":true,\"message\":\"图书丢失报告已提交\"}";
            }

        } catch (Exception e) {
            return String.format("{\"success\":false,\"message\":\"报告丢失失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    //处理读者罚款记录
    private String handleReaderFines(String path) {
        try {
            // 从查询参数获取readerId
            String query = path.contains("?") ? path.substring(path.indexOf('?') + 1) : "";
            String readerIdStr = extractQueryParam(query, "readerId");

            if (readerIdStr == null) {
                return "{\"success\":false,\"message\":\"缺少读者ID\"}";
            }

            int readerId = Integer.parseInt(readerIdStr);

            // 查询罚款记录
            List<Map<String, Object>> fines = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT f.f_id, f.reason, f.description, f.amount, f.paid_amount, " +
                            "f.f_state, f.create_date " +
                            "FROM Fine f " +
                            "WHERE f.rd_id = ? " +
                            "ORDER BY f.create_date DESC",
                    readerId
            );

            StringBuilder json = new StringBuilder();
            json.append("{\"success\":true,\"fines\":[");

            for (int i = 0; i < fines.size(); i++) {
                Map<String, Object> fine = fines.get(i);
                String description = fine.get("description") != null ?
                        fine.get("description").toString() : "";

                json.append(String.format(
                        "{\"f_id\":%d,\"reason\":\"%s\",\"description\":\"%s\"," +
                                "\"amount\":%.2f,\"paid_amount\":%.2f,\"f_state\":\"%s\",\"create_date\":\"%s\"}",
                        Integer.parseInt(fine.get("f_id").toString()),
                        escapeJson(fine.get("reason").toString()),
                        escapeJson(description),
                        Double.parseDouble(fine.get("amount").toString()),
                        Double.parseDouble(fine.get("paid_amount").toString()),
                        escapeJson(fine.get("f_state").toString()),
                        fine.get("create_date").toString()
                ));

                if (i < fines.size() - 1) {
                    json.append(",");
                }
            }

            json.append("]}");
            return json.toString();

        } catch (Exception e) {
            return String.format("{\"success\":false,\"message\":\"获取罚款记录失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    //处理图书搜索
    private String handleSearchBooks(String path) {
        try {
            // 解析查询参数
            String keyword = "";
            String category = "";
            String author = "";
            String publisher = "";

            if (path.contains("?")) {
                String query = path.substring(path.indexOf('?') + 1);
                String[] params = query.split("&");

                for (String param : params) {
                    String[] keyValue = param.split("=");
                    if (keyValue.length == 2) {
                        String key = keyValue[0];
                        String value = java.net.URLDecoder.decode(keyValue[1], "UTF-8");

                        switch (key) {
                            case "keyword":
                                keyword = value;
                                break;
                            case "author":
                                author = value;
                                break;
                            case "publisher":
                                publisher = value;
                                break;
                            case "category":
                                category = value;
                                break;
                        }
                    }
                }
            }

            System.out.println("搜索参数 - keyword: " + keyword +
                    ", author: " + author +
                    ", publisher: " + publisher +
                    ", category: " + category);

            // 构建SQL查询 - 修复字段缺失问题
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT ");
            sql.append("b.b_id, ");
            sql.append("b.b_name, ");
            sql.append("b.b_writer, ");
            sql.append("b.b_publishing_house, ");
            sql.append("c.cg_name, ");
            sql.append("b.total_number, ");
            sql.append("b.accessible_number, ");
            sql.append("COALESCE(b.value, 0.00) as value, ");  // 确保value字段
            sql.append("COALESCE(b.location_guide, '请咨询前台') as location_guide, ");
            sql.append("CASE WHEN b.accessible_number > 0 THEN '可借' ELSE '不可借' END as borrow_status ");
            sql.append("FROM Book b ");
            sql.append("LEFT JOIN Category c ON b.cg_id = c.cg_id ");
            sql.append("WHERE 1=1 ");

            List<Object> params = new ArrayList<>();

            if (!keyword.isEmpty()) {
                sql.append("AND (b.b_name LIKE ? OR b.b_writer LIKE ? OR b.b_publishing_house LIKE ?) ");
                String likeKeyword = "%" + keyword + "%";
                params.add(likeKeyword);
                params.add(likeKeyword);
                params.add(likeKeyword);
            }

            if (!author.isEmpty()) {
                sql.append("AND b.b_writer LIKE ? ");
                params.add("%" + author + "%");
            }

            if (!publisher.isEmpty()) {
                sql.append("AND b.b_publishing_house LIKE ? ");
                params.add("%" + publisher + "%");
            }

            if (!category.isEmpty()) {
                sql.append("AND c.cg_name = ? ");
                params.add(category);
            }

            sql.append("ORDER BY b.b_name ");
            sql.append("LIMIT 50");

            System.out.println("执行SQL: " + sql.toString());
            System.out.println("参数数量: " + params.size());

            List<Map<String, Object>> books = com.library.dao.StoredProcedureDAO.executeQuery(
                    sql.toString(),
                    params.toArray()
            );

            System.out.println("查询到图书数量: " + books.size());

            // 添加调试信息，查看返回的字段
            if (!books.isEmpty()) {
                System.out.println("第一本图书的字段信息:");
                Map<String, Object> firstBook = books.get(0);
                for (Map.Entry<String, Object> entry : firstBook.entrySet()) {
                    System.out.println("  字段: " + entry.getKey() + ", 值: " + entry.getValue() +
                            ", 类型: " + (entry.getValue() != null ? entry.getValue().getClass().getName() : "null"));
                }
            }

            // 如果没有结果，尝试更宽松的查询
            if (books.isEmpty() && !keyword.isEmpty()) {
                System.out.println("尝试更宽松的查询...");
                sql = new StringBuilder();
                sql.append("SELECT ");
                sql.append("b.b_id, ");
                sql.append("b.b_name, ");
                sql.append("b.b_writer, ");
                sql.append("b.b_publishing_house, ");
                sql.append("c.cg_name, ");
                sql.append("b.total_number, ");
                sql.append("b.accessible_number, ");
                sql.append("COALESCE(b.value, 0.00) as value, ");
                sql.append("COALESCE(b.location_guide, '请咨询前台') as location_guide, ");
                sql.append("CASE WHEN b.accessible_number > 0 THEN '可借' ELSE '不可借' END as borrow_status ");
                sql.append("FROM Book b ");
                sql.append("LEFT JOIN Category c ON b.cg_id = c.cg_id ");
                sql.append("WHERE b.b_name LIKE ? ");
                sql.append("ORDER BY b.b_name ");
                sql.append("LIMIT 50");

                books = com.library.dao.StoredProcedureDAO.executeQuery(
                        sql.toString(),
                        "%" + keyword + "%"
                );
                System.out.println("宽松查询结果数量: " + books.size());
            }

            return buildBooksJson(books);

        } catch (Exception e) {
            System.err.println("搜索图书错误: " + e.getMessage());
            e.printStackTrace();
            return String.format("{\"success\":false,\"message\":\"搜索图书失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    //构建图书JSON
    private String buildBooksJson(List<Map<String, Object>> books) {
        StringBuilder json = new StringBuilder();
        json.append("{\"success\":true,\"books\":[");

        for (int i = 0; i < books.size(); i++) {
            Map<String, Object> book = books.get(i);

            // 提取字段值，处理可能的null值
            int bId = book.get("b_id") != null ? Integer.parseInt(book.get("b_id").toString()) : 0;
            String bName = book.get("b_name") != null ? book.get("b_name").toString() : "未知书名";
            String bWriter = book.get("b_writer") != null ? book.get("b_writer").toString() : "未知作者";
            String bPublishingHouse = book.get("b_publishing_house") != null ?
                    book.get("b_publishing_house").toString() : "未知出版社";
            String cgName = book.get("cg_name") != null ? book.get("cg_name").toString() : "未分类";
            int totalNumber = book.get("total_number") != null ?
                    Integer.parseInt(book.get("total_number").toString()) : 0;
            int accessibleNumber = book.get("accessible_number") != null ?
                    Integer.parseInt(book.get("accessible_number").toString()) : 0;

            // 处理value字段
            double value = 0.00;
            if (book.containsKey("value") && book.get("value") != null) {
                try {
                    value = Double.parseDouble(book.get("value").toString());
                } catch (NumberFormatException e) {
                    value = 0.00;
                }
            }

            // 处理location_guide字段
            String locationGuide = book.get("location_guide") != null ?
                    book.get("location_guide").toString() : "请咨询前台";

            // 处理borrow_status字段
            String borrowStatus = book.get("borrow_status") != null ?
                    book.get("borrow_status").toString() : "未知";

            json.append(String.format(
                    "{\"b_id\":%d,\"b_name\":\"%s\",\"b_writer\":\"%s\",\"b_publishing_house\":\"%s\"," +
                            "\"cg_name\":\"%s\",\"total_number\":%d,\"accessible_number\":%d," +
                            "\"value\":%.2f,\"location_guide\":\"%s\",\"borrow_status\":\"%s\"}",
                    bId,
                    escapeJson(bName),
                    escapeJson(bWriter),
                    escapeJson(bPublishingHouse),
                    escapeJson(cgName),
                    totalNumber,
                    accessibleNumber,
                    value,
                    escapeJson(locationGuide),
                    escapeJson(borrowStatus)
            ));

            if (i < books.size() - 1) {
                json.append(",");
            }
        }

        json.append("]}");
        return json.toString();
    }

    //处理有预约借书
    private String handleBorrowWithReservation(String requestBody) {
        try {
            String reservationId = extractValue(requestBody, "reservationId");
            String borrowDays = extractValue(requestBody, "borrowDays");
            String operatorId = extractValue(requestBody, "operatorId");

            if (reservationId == null || borrowDays == null || operatorId == null) {
                return "{\"success\":false,\"message\":\"参数不完整\"}";
            }

            System.out.println("调用存储过程 BorrowWithReservation: " +
                    "reservationId=" + reservationId +
                    ", borrowDays=" + borrowDays +
                    ", operatorId=" + operatorId);

            // 调试：先查询预约信息
            List<Map<String, Object>> reservationInfo = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT r_id, rd_id, b_id, bc_id, r_state, expire_date " +
                            "FROM Reservation WHERE r_id = ? AND r_state = '待取书'",
                    Integer.parseInt(reservationId)
            );

            System.out.println("预约信息查询结果: " + reservationInfo);

            if (reservationInfo.isEmpty()) {
                return "{\"success\":false,\"message\":\"预约不存在或已处理\"}";
            }

            // 调用存储过程
            Map<String, Object> result = com.library.dao.StoredProcedureDAO.executeProcedureWithResult(
                    "BorrowWithReservation",
                    Integer.parseInt(reservationId),
                    Integer.parseInt(borrowDays),
                    Integer.parseInt(operatorId)
            );

            System.out.println("存储过程返回结果: " + result);

            // 更灵活的结果处理逻辑
            if (result != null) {
                // 检查是否有错误消息
                if (result.containsKey("result")) {
                    String resultMsg = result.get("result").toString();
                    if (resultMsg.contains("失败") || resultMsg.contains("错误") ||
                            resultMsg.contains("异常") || resultMsg.contains("不存在")) {
                        return String.format("{\"success\":false,\"message\":\"%s\"}",
                                escapeJson(resultMsg));
                    }
                }

                // 尝试获取借阅记录ID
                Object brIdObj = result.get("br_id");
                Object dueDateObj = result.get("due_date");

                if (brIdObj != null && dueDateObj != null) {
                    return String.format("{\"success\":true,\"message\":\"借书成功\",\"br_id\":%s,\"due_date\":\"%s\"}",
                            brIdObj.toString(),
                            dueDateObj.toString());
                } else {
                    // 如果存储过程执行成功但没有返回ID，尝试查询最新的借阅记录
                    int rdId = Integer.parseInt(reservationInfo.get(0).get("rd_id").toString());
                    List<Map<String, Object>> newBorrow = com.library.dao.StoredProcedureDAO.executeQuery(
                            "SELECT br_id, due_date FROM BorrowRecord " +
                                    "WHERE rd_id = ? AND b_id = ? " +
                                    "ORDER BY created_time DESC LIMIT 1",
                            rdId,
                            Integer.parseInt(reservationInfo.get(0).get("b_id").toString())
                    );

                    if (!newBorrow.isEmpty()) {
                        return String.format("{\"success\":true,\"message\":\"借书成功\",\"br_id\":%s,\"due_date\":\"%s\"}",
                                newBorrow.get(0).get("br_id").toString(),
                                newBorrow.get(0).get("due_date").toString());
                    }
                }

                // 如果到这里，说明存储过程可能执行成功但返回格式不同
                return "{\"success\":true,\"message\":\"借书操作已完成\"}";
            } else {
                // 直接检查数据库是否创建了借阅记录
                int rdId = Integer.parseInt(reservationInfo.get(0).get("rd_id").toString());
                int bId = Integer.parseInt(reservationInfo.get(0).get("b_id").toString());

                List<Map<String, Object>> checkBorrow = com.library.dao.StoredProcedureDAO.executeQuery(
                        "SELECT br_id, due_date FROM BorrowRecord " +
                                "WHERE rd_id = ? AND b_id = ? AND r_id = ? " +
                                "ORDER BY created_time DESC LIMIT 1",
                        rdId,
                        bId,
                        Integer.parseInt(reservationId)
                );

                if (!checkBorrow.isEmpty()) {
                    return String.format("{\"success\":true,\"message\":\"借书成功\",\"br_id\":%s,\"due_date\":\"%s\"}",
                            checkBorrow.get(0).get("br_id").toString(),
                            checkBorrow.get(0).get("due_date").toString());
                }

                return "{\"success\":false,\"message\":\"借书失败，请检查预约状态\"}";
            }

        } catch (Exception e) {
            System.err.println("处理借书时发生异常: " + e.getMessage());
            e.printStackTrace();

            // 尝试获取更具体的错误信息
            String errorMsg = e.getMessage();
            if (errorMsg == null) errorMsg = "未知错误";

            // 常见错误信息提取
            if (errorMsg.contains("预约记录不存在")) {
                return "{\"success\":false,\"message\":\"预约记录不存在或已处理\"}";
            } else if (errorMsg.contains("预约已过期")) {
                return "{\"success\":false,\"message\":\"预约已过期\"}";
            } else if (errorMsg.contains("读者状态异常")) {
                return "{\"success\":false,\"message\":\"读者状态异常，无法借书\"}";
            } else if (errorMsg.contains("借书时长必须在")) {
                return "{\"success\":false,\"message\":\"借书时长必须在1-90天之间\"}";
            } else if (errorMsg.contains("存储过程") && errorMsg.contains("不存在")) {
                // 可能是存储过程不存在，尝试直接执行SQL
                return tryDirectBorrow(requestBody);
            } else {
                return String.format("{\"success\":false,\"message\":\"借书失败：%s\"}",
                        escapeJson(errorMsg.length() > 100 ? errorMsg.substring(0, 100) + "..." : errorMsg));
            }
        }
    }

    //尝试直接执行借书操作
    private String tryDirectBorrow(String requestBody) {
        try {
            String reservationId = extractValue(requestBody, "reservationId");
            String borrowDays = extractValue(requestBody, "borrowDays");
            String operatorId = extractValue(requestBody, "operatorId");

            System.out.println("尝试直接执行借书操作...");

            // 直接查询预约信息
            List<Map<String, Object>> reservation = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT r.r_id, r.rd_id, r.b_id, r.bc_id, r.expire_date " +
                            "FROM Reservation r " +
                            "WHERE r.r_id = ? AND r.r_state = '待取书'",
                    Integer.parseInt(reservationId)
            );

            if (reservation.isEmpty()) {
                return "{\"success\":false,\"message\":\"预约不存在或状态不正确\"}";
            }

            Map<String, Object> res = reservation.get(0);
            int rdId = Integer.parseInt(res.get("rd_id").toString());
            int bId = Integer.parseInt(res.get("b_id").toString());
            int bcId = Integer.parseInt(res.get("bc_id").toString());

            // 计算应还日期
            String dueDate = new java.text.SimpleDateFormat("yyyy-MM-dd")
                    .format(new java.util.Date(System.currentTimeMillis() +
                            Integer.parseInt(borrowDays) * 24L * 60 * 60 * 1000));

            // 开始事务
            com.library.dao.StoredProcedureDAO.executeUpdate("START TRANSACTION");

            try {
                // 1. 创建借阅记录
                com.library.dao.StoredProcedureDAO.executeUpdate(
                        "INSERT INTO BorrowRecord (r_id, rd_id, b_id, bc_id, borrow_date, due_date, br_state, operator_id) " +
                                "VALUES (?, ?, ?, ?, CURDATE(), ?, '借出', ?)",
                        Integer.parseInt(reservationId),
                        rdId,
                        bId,
                        bcId,
                        dueDate,
                        Integer.parseInt(operatorId)
                );

                // 2. 更新预约状态
                com.library.dao.StoredProcedureDAO.executeUpdate(
                        "UPDATE Reservation SET r_state = '已完成' WHERE r_id = ?",
                        Integer.parseInt(reservationId)
                );

                // 3. 更新副本状态
                com.library.dao.StoredProcedureDAO.executeUpdate(
                        "UPDATE BookCopy SET status_detail = '已借出' WHERE bc_id = ?",
                        bcId
                );

                // 4. 更新读者借书数量
                com.library.dao.StoredProcedureDAO.executeUpdate(
                        "UPDATE Reader SET borrow_count = borrow_count + 1 WHERE rd_id = ?",
                        rdId
                );

                // 提交事务
                com.library.dao.StoredProcedureDAO.executeUpdate("COMMIT");

                // 获取新创建的借阅记录ID
                List<Map<String, Object>> newBorrow = com.library.dao.StoredProcedureDAO.executeQuery(
                        "SELECT LAST_INSERT_ID() as br_id"
                );

                if (!newBorrow.isEmpty()) {
                    return String.format("{\"success\":true,\"message\":\"借书成功\",\"br_id\":%s,\"due_date\":\"%s\"}",
                            newBorrow.get(0).get("br_id").toString(),
                            dueDate);
                } else {
                    return String.format("{\"success\":true,\"message\":\"借书成功\",\"due_date\":\"%s\"}", dueDate);
                }

            } catch (Exception e) {
                // 回滚事务
                com.library.dao.StoredProcedureDAO.executeUpdate("ROLLBACK");
                throw e;
            }

        } catch (Exception e) {
            System.err.println("直接借书操作失败: " + e.getMessage());
            return String.format("{\"success\":false,\"message\":\"借书失败：%s\"}",
                    escapeJson(e.getMessage()));
        }
    }

    //处理无预约借书
    private String handleBorrowWithoutReservation(String requestBody) {
        try {
            String readerId = extractValue(requestBody, "readerId");
            String barcode = extractValue(requestBody, "barcode");
            String borrowDays = extractValue(requestBody, "borrowDays");
            String operatorId = extractValue(requestBody, "operatorId");

            if (readerId == null || barcode == null || borrowDays == null || operatorId == null) {
                return buildErrorResponse("参数不完整");
            }

            // 根据条码获取副本ID
            List<Map<String, Object>> copyResult = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT bc_id, b_id FROM BookCopy WHERE barcode = ?",
                    barcode
            );

            if (copyResult.isEmpty()) {
                return buildErrorResponse("图书条码不存在");
            }

            int bcId = Integer.parseInt(copyResult.get(0).get("bc_id").toString());

            // 使用通用的存储过程调用方法
            Map<String, Object> result = executeProcedureWithJsonResult(
                    "BorrowWithoutReservation",
                    Integer.parseInt(readerId),
                    bcId,
                    Integer.parseInt(borrowDays),
                    Integer.parseInt(operatorId)
            );

            System.out.println("无预约借书结果: " + result);

            if (result.containsKey("error")) {
                return buildErrorResponse(result.get("error").toString());
            }

            if (result.containsKey("br_id")) {
                Map<String, Object> response = new HashMap<>();
                response.put("br_id", result.get("br_id"));
                response.put("message", "借书成功");

                if (result.containsKey("due_date")) {
                    response.put("due_date", result.get("due_date"));
                }
                if (result.containsKey("b_id")) {
                    response.put("b_id", result.get("b_id"));
                }
                if (result.containsKey("bc_id")) {
                    response.put("bc_id", result.get("bc_id"));
                }

                return buildSuccessResponse(response);
            } else if (result.containsKey("result")) {
                String resultMsg = result.get("result").toString();
                if (resultMsg.contains("成功")) {
                    return buildSuccessResponse(result);
                } else {
                    return buildErrorResponse(resultMsg);
                }
            }

            return buildErrorResponse("借书失败，请稍后重试");

        } catch (Exception e) {
            System.err.println("无预约借书失败: " + e.getMessage());
            return buildErrorResponse("借书失败: " + e.getMessage());
        }
    }

    //处理线下续借
    private String handleOfflineRenew(String requestBody) {
        try {
            String borrowRecordId = extractValue(requestBody, "borrowRecordId");
            String renewDays = extractValue(requestBody, "renewDays");
            String renewReason = extractValue(requestBody, "renewReason");
            String operatorId = extractValue(requestBody, "operatorId");

            if (borrowRecordId == null || renewDays == null || operatorId == null) {
                return "{\"success\":false,\"message\":\"参数不完整\"}";
            }

            // 调用存储过程
            Map<String, Object> result = com.library.dao.StoredProcedureDAO.executeProcedureWithResult(
                    "OfflineRenewBook",
                    Integer.parseInt(borrowRecordId),
                    Integer.parseInt(renewDays),
                    Integer.parseInt(operatorId),
                    renewReason != null ? renewReason : "读者申请续借"
            );

            if (result != null) {
                return String.format("{\"success\":true,\"message\":\"%s\",\"old_due_date\":\"%s\",\"new_due_date\":\"%s\",\"total_renew_count\":%d}",
                        result.get("result").toString(),
                        result.get("old_due_date").toString(),
                        result.get("new_due_date").toString(),
                        Integer.parseInt(result.get("total_renew_count").toString()));
            } else {
                return "{\"success\":false,\"message\":\"续借失败\"}";
            }

        } catch (Exception e) {
            return String.format("{\"success\":false,\"message\":\"续借失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    //处理罚款缴纳
    private String handlePayFine(String requestBody) {
        try {
            String fineId = extractValue(requestBody, "fineId");
            String paymentMethod = extractValue(requestBody, "paymentMethod");
            String operatorId = extractValue(requestBody, "operatorId");

            if (fineId == null || paymentMethod == null || operatorId == null) {
                return "{\"success\":false,\"message\":\"参数不完整\"}";
            }

            // 调用存储过程
            Map<String, Object> result = com.library.dao.StoredProcedureDAO.executeProcedureWithResult(
                    "PayFine",
                    Integer.parseInt(fineId),
                    paymentMethod,
                    Integer.parseInt(operatorId)
            );

            if (result != null) {
                // 获取读者ID
                List<Map<String, Object>> fineInfo = com.library.dao.StoredProcedureDAO.executeQuery(
                        "SELECT rd_id FROM Fine WHERE f_id = ?",
                        Integer.parseInt(fineId)
                );

                if (!fineInfo.isEmpty()) {
                    int rdId = Integer.parseInt(fineInfo.get(0).get("rd_id").toString());

                    // 自动检查并恢复读者状态
                    com.library.dao.StoredProcedureDAO.executeProcedureWithResult(
                            "CheckAndRestoreReaderStatus",
                            rdId
                    );
                }

                return String.format("{\"success\":true,\"message\":\"%s\",\"amount\":%.2f,\"reader_id\":%d}",
                        result.get("result").toString(),
                        Double.parseDouble(result.get("amount").toString()),
                        Integer.parseInt(result.get("reader_id").toString()));
            } else {
                return "{\"success\":false,\"message\":\"缴纳失败\"}";
            }

        } catch (Exception e) {
            return String.format("{\"success\":false,\"message\":\"缴纳失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    //处理线下还书
    private String handleProcessReturn(String requestBody) {
        try {
            String barcode = extractValue(requestBody, "barcode");
            String operatorId = extractValue(requestBody, "operatorId");

            if (barcode == null || operatorId == null) {
                return buildErrorResponse("参数不完整");
            }

            // 使用通用的存储过程调用方法
            Map<String, Object> result = executeProcedureWithJsonResult(
                    "ProcessReturn",
                    barcode,
                    Integer.parseInt(operatorId)
            );

            System.out.println("还书结果: " + result);

            if (result.containsKey("error")) {
                return buildErrorResponse(result.get("error").toString());
            }

            if (result.containsKey("result")) {
                Map<String, Object> response = new HashMap<>(result);
                response.put("message", "还书成功");
                return buildSuccessResponse(response);
            }

            return buildErrorResponse("还书失败，请稍后重试");

        } catch (Exception e) {
            System.err.println("还书失败: " + e.getMessage());
            return buildErrorResponse("还书失败: " + e.getMessage());
        }
    }

    //处理每日批处理
    private String handleDailyBatch() {
        try {
            // 使用通用的存储过程调用方法
            Map<String, Object> result = executeProcedureWithJsonResult("DailyBatchProcess");

            System.out.println("每日批处理结果: " + result);

            if (result.containsKey("error")) {
                return buildErrorResponse(result.get("error").toString());
            }

            if (result.containsKey("result")) {
                Map<String, Object> response = new HashMap<>(result);
                response.put("message", "批处理执行完成");
                return buildSuccessResponse(response);
            }

            return buildSuccessResponse(new HashMap<String, Object>() {{
                put("result", "批处理执行完成");
                put("message", "批处理执行完成");
            }});

        } catch (Exception e) {
            System.err.println("批处理失败: " + e.getMessage());
            return buildErrorResponse("批处理失败: " + e.getMessage());
        }
    }
    //从JSON中提取值
    private String extractValue(String json, String key) {
        try {
            if (json == null || json.isEmpty()) {
                return null;
            }

            // 支持字符串值：{"key":"value"}
            Pattern stringPattern = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"");
            java.util.regex.Matcher stringMatcher = stringPattern.matcher(json);

            if (stringMatcher.find()) {
                return stringMatcher.group(1);
            }

            // 支持数字值：{"key":123}
            Pattern numberPattern = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+(\\.\\d+)?)");
            java.util.regex.Matcher numberMatcher = numberPattern.matcher(json);

            if (numberMatcher.find()) {
                return numberMatcher.group(1);
            }

            return null;
        } catch (Exception e) {
            System.err.println("解析JSON时出错: " + e.getMessage());
            return null;
        }
    }

    //转义JSON字符串
    private String escapeJson(String str) {
        if (str == null) return "";

        return str.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    //发送错误响应
    private void sendError(OutputStream out, int statusCode, String message) throws IOException {
        String statusText = "";
        switch (statusCode) {
            case 400:
                statusText = "Bad Request";
                break;
            case 404:
                statusText = "Not Found";
                break;
            case 405:
                statusText = "Method Not Allowed";
                break;
            case 500:
                statusText = "Internal Server Error";
                break;
        }

        String html = "<!DOCTYPE html><html><head><title>" + statusCode + " " + statusText +
                "</title></head><body><h1>" + statusCode + " " + statusText +
                "</h1><p>" + message + "</p></body></html>";

        String header = "HTTP/1.1 " + statusCode + " " + statusText + "\r\n" +
                "Content-Type: text/html; charset=UTF-8\r\n" +
                "Content-Length: " + html.length() + "\r\n\r\n";

        out.write(header.getBytes());
        out.write(html.getBytes());

        System.err.println("❌ 错误响应 " + statusCode + ": " + message);
    }

    //根据文件名获取Content-Type
    private String getContentType(String fileName) {
        if (fileName.endsWith(".html")) return "text/html";
        if (fileName.endsWith(".css")) return "text/css";
        if (fileName.endsWith(".js")) return "application/javascript";
        if (fileName.endsWith(".json")) return "application/json";
        if (fileName.endsWith(".png")) return "image/png";
        if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) return "image/jpeg";
        if (fileName.endsWith(".gif")) return "image/gif";
        if (fileName.endsWith(".ico")) return "image/x-icon";
        return "text/plain";
    }

    //处理图书预约API
    private String handleReserveBook(String requestBody) {
        try {
            String bookIdStr = extractValue(requestBody, "bookId");
            String readerIdStr = extractValue(requestBody, "readerId");

            System.out.println("处理预约: bookId=" + bookIdStr + ", readerId=" + readerIdStr);

            if (bookIdStr == null || readerIdStr == null) {
                return "{\"success\":false,\"message\":\"参数不能为空\"}";
            }

            int bookId = Integer.parseInt(bookIdStr);
            int readerId = Integer.parseInt(readerIdStr);

            // 首先检查图书是否可借
            List<Map<String, Object>> bookCheck = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT accessible_number FROM Book WHERE b_id = ?",
                    bookId
            );

            if (bookCheck.isEmpty()) {
                return "{\"success\":false,\"message\":\"图书不存在\"}";
            }

            int accessibleNumber = Integer.parseInt(bookCheck.get(0).get("accessible_number").toString());
            if (accessibleNumber <= 0) {
                return "{\"success\":false,\"message\":\"图书已全部借出\"}";
            }

            // 检查读者是否有未完成的预约
            List<Map<String, Object>> activeReservations = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT COUNT(*) as count FROM Reservation WHERE rd_id = ? AND r_state = '待取书'",
                    readerId
            );

            int activeCount = Integer.parseInt(activeReservations.get(0).get("count").toString());
            if (activeCount >= 3) { // 假设最多同时有3个待取书预约
                return "{\"success\":false,\"message\":\"您已有3个待取书预约，请先取书或取消部分预约\"}";
            }

            // 调用存储过程 ReserveBook
            Map<String, Object> result = com.library.dao.StoredProcedureDAO.executeProcedureWithResult(
                    "ReserveBook",
                    readerId,
                    bookId
            );

            System.out.println("预约存储过程结果: " + result);

            if (result != null && result.containsKey("r_id")) {
                return String.format("{\"success\":true,\"message\":\"预约成功\",\"reservationId\":%d}",
                        Integer.parseInt(result.get("r_id").toString()));
            } else if (result != null && result.containsKey("result")) {
                // 存储过程返回了消息
                return String.format("{\"success\":false,\"message\":\"%s\"}",
                        result.get("result").toString());
            } else {
                return "{\"success\":false,\"message\":\"预约失败，请稍后重试\"}";
            }

        } catch (Exception e) {
            System.err.println("预约失败: " + e.getMessage());
            e.printStackTrace();
            return String.format("{\"success\":false,\"message\":\"预约失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    //处理统计数据API
    private String handleStatistics(String path) {
        try {
            // 解析查询参数
            String date = "";
            if (path.contains("?")) {
                String query = path.substring(path.indexOf('?') + 1);
                String[] params = query.split("&");
                for (String param : params) {
                    if (param.startsWith("date=")) {
                        date = param.substring(5);
                        break;
                    }
                }
            }

            if (date.isEmpty()) {
                date = new java.text.SimpleDateFormat("yyyy-MM-dd").format(new Date());
            }

            // 查询今日借书数量
            List<Map<String, Object>> todayBorrow = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT COUNT(*) as count FROM BorrowRecord WHERE DATE(borrow_date) = ?",
                    date
            );

            // 查询今日还书数量
            List<Map<String, Object>> todayReturn = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT COUNT(*) as count FROM BorrowRecord WHERE DATE(actual_return_date) = ?",
                    date
            );

            // 查询待收罚款数量
            List<Map<String, Object>> pendingFines = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT COUNT(*) as count FROM Fine WHERE f_state = '待支付'"
            );

            // 查询活跃读者数量
            List<Map<String, Object>> activeReaders = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT COUNT(*) as count FROM Reader WHERE state = '正常' AND borrow_count > 0"
            );

            return String.format("{\"success\":true,\"todayBorrow\":%d,\"todayReturn\":%d,\"pendingFines\":%d,\"activeReaders\":%d}",
                    Integer.parseInt(todayBorrow.get(0).get("count").toString()),
                    Integer.parseInt(todayReturn.get(0).get("count").toString()),
                    Integer.parseInt(pendingFines.get(0).get("count").toString()),
                    Integer.parseInt(activeReaders.get(0).get("count").toString()));

        } catch (Exception e) {
            return String.format("{\"success\":false,\"message\":\"获取统计数据失败:%s\"}",
                    e.getMessage().replace("\"", "'"));
        }
    }

    // 在RequestHandler类中添加这个方法
    private String extractQueryParam(String query, String paramName) {
        if (query == null || query.isEmpty()) return null;

        String[] params = query.split("&");
        for (String param : params) {
            String[] keyValue = param.split("=");
            if (keyValue.length == 2 && keyValue[0].equals(paramName)) {
                try {
                    return java.net.URLDecoder.decode(keyValue[1], "UTF-8");
                } catch (Exception e) {
                    return keyValue[1];
                }
            }
        }
        return null;
    }
    private String handleReaderRegister(String requestBody) {
        try {
            String name = extractValue(requestBody, "name");
            String phone = extractValue(requestBody, "phone");
            String email = extractValue(requestBody, "email");
            String readerType = extractValue(requestBody, "readerType");
            String password = extractValue(requestBody, "password");

            System.out.println("读者注册: name=" + name + ", phone=" + phone +
                    ", email=" + email + ", readerType=" + readerType);

            // 验证参数
            if (name == null || phone == null || readerType == null || password == null) {
                return "{\"success\":false,\"message\":\"姓名、手机号、读者类型和密码为必填项\"}";
            }

            name = name.trim();
            phone = phone.trim();
            if (email != null) email = email.trim();

            // 验证手机号格式
            if (!phone.matches("^1[3-9]\\d{9}$")) {
                return "{\"success\":false,\"message\":\"手机号格式不正确\"}";
            }

            // 检查手机号是否已存在
            List<Map<String, Object>> existingReader = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT rd_id FROM Reader WHERE phone = ?", phone
            );

            if (!existingReader.isEmpty()) {
                return "{\"success\":false,\"message\":\"手机号已被注册\"}";
            }

            List<Map<String, Object>> existingUser = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT user_id FROM User WHERE login_id = ?", phone
            );

            if (!existingUser.isEmpty()) {
                return "{\"success\":false,\"message\":\"手机号已被注册\"}";
            }

            // 根据读者类型设置最大借书量
            int maxBorrowLimit;
            switch (readerType) {
                case "student":
                    maxBorrowLimit = 15;
                    break;
                case "teacher":
                    maxBorrowLimit = 20;
                    break;
                case "staff":
                    maxBorrowLimit = 10;
                    break;
                case "other":
                    maxBorrowLimit = 8;
                    break;
                default:
                    return "{\"success\":false,\"message\":\"读者类型不正确\"}";
            }

            // 方法1：先获取当前最大rd_id，然后插入，再查询
            System.out.println("开始插入读者信息...");

            // 先获取当前最大的rd_id
            List<Map<String, Object>> maxIdResult = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT MAX(rd_id) as max_id FROM Reader"
            );

            int maxRdId = 0;
            if (!maxIdResult.isEmpty() && maxIdResult.get(0).get("max_id") != null) {
                maxRdId = Integer.parseInt(maxIdResult.get(0).get("max_id").toString());
            }
            System.out.println("当前最大读者ID: " + maxRdId);

            // 插入读者信息
            int rows;
            if (email != null && !email.isEmpty()) {
                if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
                    return "{\"success\":false,\"message\":\"邮箱格式不正确\"}";
                }

                rows = com.library.dao.StoredProcedureDAO.executeUpdate(
                        "INSERT INTO Reader (rd_name, phone, email, rd_type, max_borrow_limit, expiry_date, state) " +
                                "VALUES (?, ?, ?, ?, ?, DATE_ADD(CURDATE(), INTERVAL 5 YEAR), '正常')",
                        name, phone, email, readerType, maxBorrowLimit
                );
            } else {
                rows = com.library.dao.StoredProcedureDAO.executeUpdate(
                        "INSERT INTO Reader (rd_name, phone, email, rd_type, max_borrow_limit, expiry_date, state) " +
                                "VALUES (?, ?, NULL, ?, ?, DATE_ADD(CURDATE(), INTERVAL 5 YEAR), '正常')",
                        name, phone, readerType, maxBorrowLimit
                );
            }

            System.out.println("Reader表插入结果: rows=" + rows);

            if (rows == 0) {
                return "{\"success\":false,\"message\":\"注册读者信息失败\"}";
            }

            // 方法2：直接通过手机号查询新插入的读者ID（更可靠）
            List<Map<String, Object>> newReader = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT rd_id FROM Reader WHERE phone = ? ORDER BY rd_id DESC LIMIT 1", phone
            );

            if (newReader.isEmpty()) {
                // 如果通过手机号查不到，尝试LAST_INSERT_ID
                newReader = com.library.dao.StoredProcedureDAO.executeQuery(
                        "SELECT LAST_INSERT_ID() as rd_id"
                );
            }

            if (newReader.isEmpty()) {
                System.err.println("严重错误：无法获取新插入的读者ID！");
                // 回滚：删除可能已插入的读者记录
                com.library.dao.StoredProcedureDAO.executeUpdate(
                        "DELETE FROM Reader WHERE phone = ? AND rd_name = ?",
                        phone, name
                );
                return "{\"success\":false,\"message\":\"无法获取读者ID\"}";
            }

            int rdId = 0;
            try {
                Object rdIdObj = newReader.get(0).get("rd_id");
                if (rdIdObj != null) {
                    rdId = Integer.parseInt(rdIdObj.toString());
                }
            } catch (Exception e) {
                System.err.println("解析读者ID失败: " + e.getMessage());
            }

            System.out.println("获取到的读者ID: " + rdId);

            if (rdId <= 0) {
                return "{\"success\":false,\"message\":\"获取读者ID失败\"}";
            }

            // 验证读者记录确实存在
            List<Map<String, Object>> verifyReader = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT rd_id, rd_name, phone FROM Reader WHERE rd_id = ?", rdId
            );

            if (verifyReader.isEmpty()) {
                System.err.println("警告：读者ID " + rdId + " 在数据库中不存在！");
                return "{\"success\":false,\"message\":\"读者记录验证失败\"}";
            } else {
                System.out.println("读者验证成功 - ID: " + rdId + ", 姓名: " +
                        verifyReader.get(0).get("rd_name") + ", 手机: " +
                        verifyReader.get(0).get("phone"));
            }

            // 方法3：直接使用已知的rdId插入User表
            System.out.println("开始插入User表，entity_id=" + rdId);

            int userRows = com.library.dao.StoredProcedureDAO.executeUpdate(
                    "INSERT INTO User (login_id, password, user_type, entity_id) " +
                            "VALUES (?, ?, 'reader', ?)",
                    phone, password, rdId
            );

            System.out.println("User表插入结果: rows=" + userRows);

            if (userRows == 0) {
                // 回滚：删除读者记录
                com.library.dao.StoredProcedureDAO.executeUpdate(
                        "DELETE FROM Reader WHERE rd_id = ?",
                        rdId
                );
                return "{\"success\":false,\"message\":\"创建用户账号失败\"}";
            }

            // 验证User表插入
            List<Map<String, Object>> verifyUser = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT user_id, login_id, entity_id, user_type FROM User " +
                            "WHERE login_id = ? AND user_type = 'reader' AND entity_id = ?",
                    phone, rdId
            );

            if (!verifyUser.isEmpty()) {
                System.out.println("User表验证成功:");
                System.out.println("  user_id: " + verifyUser.get(0).get("user_id"));
                System.out.println("  login_id: " + verifyUser.get(0).get("login_id"));
                System.out.println("  entity_id: " + verifyUser.get(0).get("entity_id"));
                System.out.println("  user_type: " + verifyUser.get(0).get("user_type"));
            } else {
                System.err.println("警告：无法验证User表插入！");
            }

            System.out.println("注册成功完成 - 读者ID: " + rdId);

            return String.format("{\"success\":true,\"message\":\"注册成功！您的读者ID是：%d\",\"readerId\":%d}",
                    rdId, rdId);

        } catch (NumberFormatException e) {
            System.err.println("数字格式转换错误: " + e.getMessage());
            return "{\"success\":false,\"message\":\"注册失败：数据格式错误\"}";
        } catch (Exception e) {
            System.err.println("读者注册失败: " + e.getMessage());
            e.printStackTrace();
            return String.format("{\"success\":false,\"message\":\"注册失败:%s\"}",
                    e.getMessage().replace("\"", "'").replace("\n", " "));
        }
    }
    //测试预约状态
    private String handleTestReservation(String path) {
        try {
            String query = path.contains("?") ? path.substring(path.indexOf('?') + 1) : "";
            String reservationIdStr = extractQueryParam(query, "reservationId");

            if (reservationIdStr == null) {
                return "{\"error\":\"需要reservationId参数\"}";
            }

            List<Map<String, Object>> result = com.library.dao.StoredProcedureDAO.executeQuery(
                    "SELECT r.r_id, r.rd_id, r.b_id, r.bc_id, r.reserve_date, r.expire_date, " +
                            "r.r_state, b.b_name, rd.rd_name " +
                            "FROM Reservation r " +
                            "LEFT JOIN Book b ON r.b_id = b.b_id " +
                            "LEFT JOIN Reader rd ON r.rd_id = rd.rd_id " +
                            "WHERE r.r_id = ?",
                    Integer.parseInt(reservationIdStr)
            );

            if (!result.isEmpty()) {
                // 手动构建JSON
                Map<String, Object> data = result.get(0);
                StringBuilder json = new StringBuilder();
                json.append("{\"success\":true,\"data\":{");

                boolean first = true;
                for (Map.Entry<String, Object> entry : data.entrySet()) {
                    if (!first) {
                        json.append(",");
                    }
                    first = false;

                    String key = entry.getKey();
                    Object value = entry.getValue();

                    json.append("\"").append(key).append("\":");

                    if (value == null) {
                        json.append("null");
                    } else if (value instanceof Number) {
                        json.append(value);
                    } else if (value instanceof Boolean) {
                        json.append(value);
                    } else {
                        json.append("\"").append(escapeJson(value.toString())).append("\"");
                    }
                }

                json.append("}}");
                return json.toString();
            } else {
                return "{\"success\":false,\"message\":\"预约不存在\"}";
            }

        } catch (Exception e) {
            return "{\"error\":\"" + e.getMessage() + "\"}";
        }
    }
    //通用方法：处理存储过程返回结果，转换为标准JSON格式
    private Map<String, Object> executeProcedureWithJsonResult(String procedureName, Object... params) {
        try {
            System.out.println("执行存储过程: " + procedureName + ", 参数: " + Arrays.toString(params));

            // 调用原来的方法
            Map<String, Object> result = com.library.dao.StoredProcedureDAO.executeProcedureWithResult(procedureName, params);

            System.out.println("存储过程原始返回: " + result);

            if (result == null) {
                System.out.println("存储过程返回null，可能执行成功但没有返回值");
                Map<String, Object> emptyResult = new HashMap<>();
                emptyResult.put("result", "操作成功完成");
                return emptyResult;
            }

            // 确保返回的Map是有效的
            return result;

        } catch (Exception e) {
            System.err.println("执行存储过程 " + procedureName + " 失败: " + e.getMessage());
            e.printStackTrace();

            Map<String, Object> errorResult = new HashMap<>();
            errorResult.put("error", e.getMessage());
            errorResult.put("result", "操作失败: " + e.getMessage());
            return errorResult;
        }
    }

    //构建标准化的成功响应
    private String buildSuccessResponse(Map<String, Object> result) {
        try {
            StringBuilder json = new StringBuilder();
            json.append("{\"success\":true");

            if (result != null) {
                for (Map.Entry<String, Object> entry : result.entrySet()) {
                    String key = entry.getKey();
                    Object value = entry.getValue();

                    // 跳过错误信息
                    if ("error".equals(key)) {
                        continue;
                    }

                    json.append(",\"");
                    json.append(key);
                    json.append("\":");

                    if (value == null) {
                        json.append("null");
                    } else if (value instanceof Number) {
                        json.append(value);
                    } else if (value instanceof Boolean) {
                        json.append(value);
                    } else {
                        // 如果是字符串，尝试判断是否为JSON
                        String strValue = value.toString();
                        if ((strValue.startsWith("{") && strValue.endsWith("}")) ||
                                (strValue.startsWith("[") && strValue.endsWith("]"))) {
                            json.append(strValue);
                        } else {
                            json.append("\"").append(escapeJson(strValue)).append("\"");
                        }
                    }
                }
            }

            json.append("}");
            return json.toString();

        } catch (Exception e) {
            System.err.println("构建响应失败: " + e.getMessage());
            return "{\"success\":false,\"message\":\"构建响应失败\"}";
        }
    }
    //构建标准化的失败响应
    private String buildErrorResponse(String message) {
        return String.format("{\"success\":false,\"message\":\"%s\"}", escapeJson(message));
    }
}