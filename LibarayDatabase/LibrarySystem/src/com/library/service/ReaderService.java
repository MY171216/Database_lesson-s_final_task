// com.library.server.ReaderService.java
package com.library.service;

import com.library.dao.ReaderDAO;
import com.library.model.Reader;
import java.sql.SQLException;

//读者服务类
public class ReaderService {

    //读者登录
    public static Reader login(String phone, String password) {
        try {
            return ReaderDAO.validateLogin(phone, password);
        } catch (SQLException e) {
            System.err.println("登录时数据库错误: " + e.getMessage());
            return null;
        }
    }

    //获取读者信息
    public static Reader getReaderInfo(int rdId) {
        try {
            return ReaderDAO.getReaderById(rdId);
        } catch (SQLException e) {
            System.err.println("获取读者信息时错误: " + e.getMessage());
            return null;
        }
    }

    //根据手机号获取读者信息
    public static Reader getReaderInfoByPhone(String phone) {
        try {
            return ReaderDAO.getReaderByPhone(phone);
        } catch (SQLException e) {
            System.err.println("根据手机号获取读者信息时错误: " + e.getMessage());
            return null;
        }
    }

    //更新读者信息
    public static boolean updateReaderInfo(Reader reader) {
        try {
            return ReaderDAO.updateReader(reader);
        } catch (SQLException e) {
            System.err.println("更新读者信息时错误: " + e.getMessage());
            return false;
        }
    }

    //测试：显示所有读者
    public static void testGetAllReaders() {
        try {
            System.out.println("=== 测试：获取所有读者 ===");
            var readers = ReaderDAO.getAllReaders();

            for (Reader reader : readers) {
                System.out.println(reader);
            }

            System.out.println("共 " + readers.size() + " 位读者");

        } catch (SQLException e) {
            System.err.println("测试获取读者时错误: " + e.getMessage());
        }
    }
}