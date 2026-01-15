// com.library.dao.StoredProcedureDAO.java
package com.library.dao;

import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

//存储过程调用工具类
public class StoredProcedureDAO {

    //执行无返回结果的存储过程
    public static boolean executeProcedure(String procedureName, Object... params) throws SQLException {
        try (Connection conn = DBUtil.getConnection();
             CallableStatement cstmt = buildCallableStatement(conn, procedureName, params)) {

            return cstmt.execute();
        }
    }

    //执行有返回结果的存储过程（返回单行结果）
    public static Map<String, Object> executeProcedureWithResult(String procedureName, Object... params)
            throws SQLException {
        try (Connection conn = DBUtil.getConnection();
             CallableStatement cstmt = buildCallableStatement(conn, procedureName, params)) {

            boolean hasResult = cstmt.execute();
            if (hasResult) {
                try (ResultSet rs = cstmt.getResultSet()) {
                    if (rs.next()) {
                        ResultSetMetaData metaData = rs.getMetaData();
                        int columnCount = metaData.getColumnCount();
                        Map<String, Object> result = new HashMap<>();

                        for (int i = 1; i <= columnCount; i++) {
                            String columnName = metaData.getColumnName(i);
                            result.put(columnName, rs.getObject(i));
                        }
                        return result;
                    }
                }
            }
            return null;
        }
    }

    //执行有返回结果的存储过程（返回多行结果）
    public static List<Map<String, Object>> executeProcedureWithResults(String procedureName, Object... params)
            throws SQLException {
        List<Map<String, Object>> results = new ArrayList<>();

        try (Connection conn = DBUtil.getConnection();
             CallableStatement cstmt = buildCallableStatement(conn, procedureName, params)) {

            boolean hasResult = cstmt.execute();
            while (hasResult) {
                try (ResultSet rs = cstmt.getResultSet()) {
                    ResultSetMetaData metaData = rs.getMetaData();
                    int columnCount = metaData.getColumnCount();

                    while (rs.next()) {
                        Map<String, Object> row = new HashMap<>();
                        for (int i = 1; i <= columnCount; i++) {
                            String columnName = metaData.getColumnName(i);
                            row.put(columnName, rs.getObject(i));
                        }
                        results.add(row);
                    }
                }
                hasResult = cstmt.getMoreResults();
            }
        }
        return results;
    }

    //构建CallableStatement
    private static CallableStatement buildCallableStatement(Connection conn, String procedureName, Object... params)
            throws SQLException {
        StringBuilder sql = new StringBuilder("CALL " + procedureName + "(");
        for (int i = 0; i < params.length; i++) {
            sql.append("?");
            if (i < params.length - 1) sql.append(",");
        }
        sql.append(")");

        CallableStatement cstmt = conn.prepareCall(sql.toString());

        for (int i = 0; i < params.length; i++) {
            cstmt.setObject(i + 1, params[i]);
        }

        return cstmt;
    }

    //执行查询SQL
    public static List<Map<String, Object>> executeQuery(String sql, Object... params) throws SQLException {
        List<Map<String, Object>> results = new ArrayList<>();

        try (Connection conn = DBUtil.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            for (int i = 0; i < params.length; i++) {
                pstmt.setObject(i + 1, params[i]);
            }

            try (ResultSet rs = pstmt.executeQuery()) {
                ResultSetMetaData metaData = rs.getMetaData();
                int columnCount = metaData.getColumnCount();

                while (rs.next()) {
                    Map<String, Object> row = new HashMap<>();
                    for (int i = 1; i <= columnCount; i++) {
                        String columnName = metaData.getColumnLabel(i);
                        row.put(columnName, rs.getObject(i));
                    }
                    results.add(row);
                }
            }
        }
        return results;
    }

    //执行更新SQL
    public static int executeUpdate(String sql, Object... params) throws SQLException {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            for (int i = 0; i < params.length; i++) {
                pstmt.setObject(i + 1, params[i]);
            }

            return pstmt.executeUpdate();
        }
    }
}