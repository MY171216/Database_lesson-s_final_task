// com.library.dao.ReaderDAO.java
package com.library.dao;

import com.library.model.Reader;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

//读者数据访问类
public class ReaderDAO {

    //根据手机号获取读者信息
    public static Reader getReaderByPhone(String phone) throws SQLException {
        String sql = "SELECT * FROM Reader WHERE phone = ?";

        try (Connection conn = DBUtil.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, phone);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                return mapResultSetToReader(rs);
            }
        }
        return null;
    }

    //根据读者ID获取读者信息
    public static Reader getReaderById(int rdId) throws SQLException {
        String sql = "SELECT * FROM Reader WHERE rd_id = ?";

        try (Connection conn = DBUtil.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setInt(1, rdId);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                return mapResultSetToReader(rs);
            }
        }
        return null;
    }

    //验证读者登录
    public static Reader validateLogin(String phone, String password) throws SQLException {
        // 首先从User表验证登录
        String userSql = "SELECT u.entity_id FROM User u " +
                "WHERE u.login_id = ? AND u.password = ? AND u.user_type = 'reader'";

        try (Connection conn = DBUtil.getConnection();
             PreparedStatement stmt = conn.prepareStatement(userSql)) {

            stmt.setString(1, phone);
            stmt.setString(2, password);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                int rdId = rs.getInt("entity_id");
                // 然后获取读者详细信息
                return getReaderById(rdId);
            }
        }
        return null;
    }

    //更新读者信息
    public static boolean updateReader(Reader reader) throws SQLException {
        String sql = "UPDATE Reader SET " +
                "rd_name = ?, email = ? " +
                "WHERE rd_id = ?";

        try (Connection conn = DBUtil.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, reader.getRdName());
            stmt.setString(2, reader.getEmail());
            stmt.setInt(3, reader.getRdId());

            int rows = stmt.executeUpdate();
            return rows > 0;
        }
    }

    //将ResultSet映射为Reader对象
    private static Reader mapResultSetToReader(ResultSet rs) throws SQLException {
        return new Reader(
                rs.getInt("rd_id"),
                rs.getString("rd_name"),
                rs.getString("rd_type"),
                rs.getString("state"),
                rs.getString("phone"),
                rs.getString("email"),
                rs.getInt("borrow_count"),
                rs.getInt("max_borrow_limit"),
                rs.getDate("register_date"),
                rs.getDate("expiry_date"),
                rs.getDouble("penalty_amount")
        );
    }

    //测试方法：获取所有读者
    public static List<Reader> getAllReaders() throws SQLException {
        List<Reader> readers = new ArrayList<>();
        String sql = "SELECT * FROM Reader LIMIT 10";

        try (Connection conn = DBUtil.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                readers.add(mapResultSetToReader(rs));
            }
        }
        return readers;
    }
}