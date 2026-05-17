package util;

import db.DatabaseConfig;
import model.CanBo;
import model.PhongThi;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Base64;

public class PhanCongManager {

    // Class để chứa dữ liệu Excel (byte array) và tên file
    public static class ExcelFileData {
        public String fileName;
        public byte[] excelData;
        public String base64Data;
        
        public ExcelFileData(String fileName, byte[] excelData) {
            this.fileName = fileName;
            this.excelData = excelData;
            this.base64Data = Base64.getEncoder().encodeToString(excelData);
        }
    }

    public static String phanCongVaXuatFile(int n, int m, int caThi) {
        Connection conn = DatabaseConfig.getConnection();
        if (conn == null) return "Lỗi: Không kết nối được Database";

        if (m < 2 * n) {
            return "Lỗi: Số giám thị (" + m + ") không đủ cho " + n + " phòng thi (cần ít nhất " + (2 * n) + ")";
        }

        try {
            // 1. Lấy tất cả phòng thi cần thiết (sắp xếp từ 1)
            List<PhongThi> dsPhong = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT so_phong, dia_diem FROM phong_thi ORDER BY CAST(so_phong AS UNSIGNED) LIMIT " + n)) {
                while (rs.next()) {
                    dsPhong.add(new PhongThi(rs.getString("so_phong"), rs.getString("dia_diem")));
                }
            }

            if (dsPhong.size() < n) return "Lỗi: Database chỉ có " + dsPhong.size() + " phòng thi, không đủ " + n;

            // 2. Lấy TẤT CẢ cán bộ trong DB
            List<CanBo> tatCaCanBo = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT ma_gv, ho_ten, ngay_sinh, don_vi FROM can_bo")) {
                while (rs.next()) {
                    tatCaCanBo.add(new CanBo(rs.getString("ma_gv"), rs.getString("ho_ten"), rs.getString("ngay_sinh"), rs.getString("don_vi")));
                }
            }

            if (tatCaCanBo.size() < m) return "Lỗi: Database tổng cộng chỉ có " + tatCaCanBo.size() + " cán bộ, không đủ số lượng " + m + " yêu cầu.";

            // ------------------------------------------------------------------
            // THUẬT TOÁN BỐC THĂM VÀ KIỂM TRA ĐIỀU KIỆN 
            // ------------------------------------------------------------------
            Map<String, Set<String>> historyRooms = new HashMap<>();
            Map<String, Set<String>> historyPairs = new HashMap<>();

            // Đọc lịch sử các ca trước (Chỉ đọc các ca < caThi, nên chạy lại ca nào thì lịch sử của ca đó bị bỏ qua)
            String sqlHistory = "SELECT so_phong, giam_thi_1, giam_thi_2 FROM phan_cong WHERE ca_thi < ?";
            try (PreparedStatement ps = conn.prepareStatement(sqlHistory)) {
                ps.setInt(1, caThi);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    String room = rs.getString("so_phong");
                    String gt1 = rs.getString("giam_thi_1");
                    String gt2 = rs.getString("giam_thi_2");

                    if (gt1 != null) {
                        historyRooms.computeIfAbsent(gt1, k -> new HashSet<>()).add(room);
                        if (gt2 != null) historyPairs.computeIfAbsent(gt1, k -> new HashSet<>()).add(gt2);
                    }
                    if (gt2 != null) {
                        historyRooms.computeIfAbsent(gt2, k -> new HashSet<>()).add(room);
                        if (gt1 != null) historyPairs.computeIfAbsent(gt2, k -> new HashSet<>()).add(gt1);
                    }
                }
            }

            boolean isValid = false;
            int maxRetries = 50000;
            int attempt = 0;
            List<CanBo> dsCanBo = new ArrayList<>();

            while (!isValid && attempt < maxRetries) {
                Collections.shuffle(tatCaCanBo);
                dsCanBo = new ArrayList<>(tatCaCanBo.subList(0, m)); 
                
                isValid = true;

                for (int i = 0; i < n; i++) {
                    CanBo gt1 = dsCanBo.get(i * 2);
                    CanBo gt2 = dsCanBo.get(i * 2 + 1);
                    PhongThi pt = dsPhong.get(i);

                    Set<String> r1 = historyRooms.getOrDefault(gt1.getMaGV(), Collections.emptySet());
                    Set<String> r2 = historyRooms.getOrDefault(gt2.getMaGV(), Collections.emptySet());
                    Set<String> p1 = historyPairs.getOrDefault(gt1.getMaGV(), Collections.emptySet());

                    if (r1.contains(pt.getSoPhong()) || r2.contains(pt.getSoPhong()) || p1.contains(gt2.getMaGV())) {
                        isValid = false;
                        break; 
                    }
                }
                attempt++;
            }

            String warningMsg = "";
            if (!isValid) {
                Collections.shuffle(tatCaCanBo);
                dsCanBo = new ArrayList<>(tatCaCanBo.subList(0, m));
                warningMsg = "\n⚠️ CẢNH BÁO: Không thể tìm ra nhóm " + m + " người thỏa mãn 100% luật chống lặp phòng/cặp. Hệ thống đã bốc ngẫu nhiên dự phòng!";
            }
            // ------------------------------------------------------------------

            // Cập nhật DB: Xóa ca thi này (nếu đã có từ trước) để ghi đè
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM phan_cong WHERE ca_thi = ?")) {
                ps.setInt(1, caThi);
                ps.executeUpdate();
            }

            String sqlInsertPC = "INSERT INTO phan_cong (ca_thi, so_phong, giam_thi_1, giam_thi_2) VALUES (?, ?, ?, ?)";
            List<PhanCongData> pcList = new ArrayList<>();

            try (PreparedStatement ps = conn.prepareStatement(sqlInsertPC)) {
                for (int i = 0; i < n; i++) {
                    CanBo gt1 = dsCanBo.get(i * 2);
                    CanBo gt2 = dsCanBo.get(i * 2 + 1);
                    PhongThi pt = dsPhong.get(i);

                    ps.setInt(1, caThi);
                    ps.setString(2, pt.getSoPhong());
                    ps.setString(3, gt1.getMaGV());
                    ps.setString(4, gt2.getMaGV());
                    ps.addBatch();

                    pcList.add(new PhanCongData(pt.getSoPhong(), gt1, gt2));
                }
                ps.executeBatch();
            }

            // Phân công giám sát - Logic mới: chia đều giám sát cho từng phòng
            // (Mỗi phòng có thể có nhiều giám sát)
            List<CanBo> dsGiamSat = dsCanBo.subList(2 * n, m);
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM giam_sat WHERE ca_thi = ?")) {
                ps.setInt(1, caThi);
                ps.executeUpdate();
            }

            String sqlInsertGS = "INSERT INTO giam_sat (ca_thi, ma_gv, phong_tu, phong_den) VALUES (?, ?, ?, ?)";
            List<GiamSatData> gsList = new ArrayList<>();

            if (!dsGiamSat.isEmpty()) {
                int k = dsGiamSat.size();
                int giamSatPerPhong = k / n;        // Giám sát cho mỗi phòng
                int duGiamSat = k % n;              // Phòng cuối cùng được thêm
                
                try (PreparedStatement ps = conn.prepareStatement(sqlInsertGS)) {
                    int giamSatIdx = 0;
                    
                    for (int i = 0; i < n; i++) {
                        PhongThi phong = dsPhong.get(i);
                        // Phòng đầu (duGiamSat) sẽ được thêm 1 giám sát
                        int numGS = giamSatPerPhong + (i < duGiamSat ? 1 : 0);
                        
                        for (int j = 0; j < numGS; j++) {
                            if (giamSatIdx >= dsGiamSat.size()) break;
                            
                            CanBo gs = dsGiamSat.get(giamSatIdx++);
                            ps.setInt(1, caThi);
                            ps.setString(2, gs.getMaGV());
                            // phong_tu và phong_den cùng là phòng này (mỗi giám sát cho 1 phòng)
                            ps.setString(3, phong.getSoPhong());
                            ps.setString(4, phong.getSoPhong());
                            ps.addBatch();
                            
                            gsList.add(new GiamSatData(gs, phong.getSoPhong(), phong.getSoPhong()));
                        }
                    }
                    ps.executeBatch();
                }
            }

            // Tạo dữ liệu Excel (không lưu file, chỉ trả về byte array)
            String fNamePC = "DANHSACH_PHANCONG_Ca" + caThi + ".XLSX";
            String fNameGS = "DANHSACH_GIAMSAT_Ca" + caThi + ".XLSX";
            
            ExcelFileData excelPC = taoExcelPhanCong(pcList, caThi);
            ExcelFileData excelGS = taoExcelGiamSat(gsList, caThi);
            
            // Trả về dữ liệu Excel dạng Base64 để Client lưu
            String resultMsg = "Phân công thành công cho " + n + " phòng và " + m + " cán bộ!" + warningMsg;
            String jsonResult = "{\"status\":\"success\",\"message\":\"" + resultMsg.replace("\"", "\\\"").replace("\n", "\\n") + "\"," +
                    "\"files\":[" +
                    "{\"fileName\":\"" + fNamePC + "\",\"base64\":\"" + excelPC.base64Data + "\"}," +
                    "{\"fileName\":\"" + fNameGS + "\",\"base64\":\"" + excelGS.base64Data + "\"}" +
                    "]}";
            
            return jsonResult;

        } catch (Exception e) {
            e.printStackTrace();
            return "Lỗi trong quá trình phân công (Lưu ý: Tắt file Excel nếu đang mở): " + e.getMessage();
        }
    }

    private static void taoHeaderChung(Workbook wb, Sheet sheet, int totalCols, String titleText) {
        CellStyle titleQuocHieuStyle = wb.createCellStyle();
        Font fQuocHieu = wb.createFont();
        fQuocHieu.setFontName("Times New Roman");
        fQuocHieu.setFontHeightInPoints((short) 13);
        fQuocHieu.setBold(true);
        titleQuocHieuStyle.setFont(fQuocHieu);
        titleQuocHieuStyle.setAlignment(HorizontalAlignment.CENTER);

        CellStyle titleDateStyle = wb.createCellStyle();
        Font fDate = wb.createFont();
        fDate.setFontName("Times New Roman");
        fDate.setFontHeightInPoints((short) 13);
        fDate.setItalic(true);
        titleDateStyle.setFont(fDate);
        titleDateStyle.setAlignment(HorizontalAlignment.RIGHT);

        CellStyle titleMainStyle = wb.createCellStyle();
        Font fMain = wb.createFont();
        fMain.setFontName("Times New Roman");
        fMain.setFontHeightInPoints((short) 16);
        fMain.setBold(true);
        titleMainStyle.setFont(fMain);
        titleMainStyle.setAlignment(HorizontalAlignment.CENTER);

        Row r0 = sheet.createRow(0);
        Cell c0 = r0.createCell(0);
        c0.setCellValue("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM");
        c0.setCellStyle(titleQuocHieuStyle);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, totalCols - 1));

        Row r1 = sheet.createRow(1);
        Cell c1 = r1.createCell(0);
        c1.setCellValue("Độc lập - Tự do - Hạnh phúc");
        c1.setCellStyle(titleQuocHieuStyle);
        sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, totalCols - 1));

        Row r2 = sheet.createRow(2);
        Cell c2 = r2.createCell(0);
        String dateStr = new SimpleDateFormat("dd").format(new Date());
        String monthStr = new SimpleDateFormat("MM").format(new Date());
        String yearStr = new SimpleDateFormat("yyyy").format(new Date());
        c2.setCellValue("Đà Nẵng, ngày " + dateStr + " tháng " + monthStr + " năm " + yearStr);
        c2.setCellStyle(titleDateStyle);
        sheet.addMergedRegion(new CellRangeAddress(2, 2, 0, totalCols - 1));

        Row r4 = sheet.createRow(4);
        Cell c4 = r4.createCell(0);
        c4.setCellValue(titleText);
        c4.setCellStyle(titleMainStyle);
        sheet.addMergedRegion(new CellRangeAddress(4, 4, 0, totalCols - 1));
    }

    private static CellStyle createTableStyle(Workbook wb, boolean isHeader, boolean isCenter) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setFontName("Times New Roman");
        font.setFontHeightInPoints((short) 12);
        if (isHeader) font.setBold(true);
        style.setFont(font);
        
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        if (isCenter) {
            style.setAlignment(HorizontalAlignment.CENTER);
        } else {
            style.setAlignment(HorizontalAlignment.LEFT);
        }
        return style;
    }

    private static ExcelFileData taoExcelPhanCong(List<PhanCongData> pcList, int caThi) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (Workbook wb = new XSSFWorkbook()) {
            final int ROWS_PER_SHEET = 24;
            int totalSheets = (pcList.size() * 2 + ROWS_PER_SHEET - 1) / ROWS_PER_SHEET;
            
            for (int sheetIdx = 0; sheetIdx < totalSheets; sheetIdx++) {
                Sheet sheet = wb.createSheet("PhanCong_" + (sheetIdx + 1));
                
                int startIdx = (sheetIdx * ROWS_PER_SHEET) / 2;
                int endIdx = Math.min(startIdx + (ROWS_PER_SHEET / 2), pcList.size());
                if (sheetIdx == totalSheets - 1) endIdx = pcList.size();
                
                String title = "DANH SÁCH PHÂN CÔNG CA THI " + String.format("%02d", caThi) + 
                               " (Trang " + (sheetIdx + 1) + "/" + totalSheets + ")";
                taoHeaderChung(wb, sheet, 6, title);

                CellStyle headerStyle = createTableStyle(wb, true, true);
                CellStyle centerStyle = createTableStyle(wb, false, true);
                CellStyle leftStyle = createTableStyle(wb, false, false);

                Row r6 = sheet.createRow(6);
                Row r7 = sheet.createRow(7);
                
                for (int i = 0; i <= 5; i++) {
                    Cell cell6 = r6.createCell(i);
                    cell6.setCellStyle(headerStyle);
                    Cell cell7 = r7.createCell(i);
                    cell7.setCellStyle(headerStyle);
                }

                r6.getCell(0).setCellValue("STT");
                sheet.addMergedRegion(new CellRangeAddress(6, 7, 0, 0));

                r6.getCell(1).setCellValue("Mã GV");
                sheet.addMergedRegion(new CellRangeAddress(6, 7, 1, 1));

                r6.getCell(2).setCellValue("Họ và tên");
                sheet.addMergedRegion(new CellRangeAddress(6, 7, 2, 2));

                r6.getCell(3).setCellValue("GIÁM THỊ");
                sheet.addMergedRegion(new CellRangeAddress(6, 6, 3, 4));
                r7.getCell(3).setCellValue("Giám thị 1");
                r7.getCell(4).setCellValue("Giám thị 2");

                r6.getCell(5).setCellValue("Phòng thi");
                sheet.addMergedRegion(new CellRangeAddress(6, 7, 5, 5));

                int rowIdx = 8;
                int stt = 1;
                for (int i = startIdx; i < endIdx; i++) {
                    PhanCongData pc = pcList.get(i);
                    
                    Row row1 = sheet.createRow(rowIdx++);
                    Cell c0_1 = row1.createCell(0); c0_1.setCellValue(String.format("%02d", stt++)); c0_1.setCellStyle(centerStyle);
                    Cell c1_1 = row1.createCell(1); c1_1.setCellValue(pc.gt1.getMaGV()); c1_1.setCellStyle(centerStyle);
                    Cell c2_1 = row1.createCell(2); c2_1.setCellValue(pc.gt1.getHoTen()); c2_1.setCellStyle(leftStyle);
                    Cell c3_1 = row1.createCell(3); c3_1.setCellValue("X"); c3_1.setCellStyle(centerStyle);
                    Cell c4_1 = row1.createCell(4); c4_1.setCellValue(""); c4_1.setCellStyle(centerStyle);
                    Cell c5_1 = row1.createCell(5); c5_1.setCellValue(pc.soPhong); c5_1.setCellStyle(centerStyle);

                    Row row2 = sheet.createRow(rowIdx++);
                    Cell c0_2 = row2.createCell(0); c0_2.setCellValue(String.format("%02d", stt++)); c0_2.setCellStyle(centerStyle);
                    Cell c1_2 = row2.createCell(1); c1_2.setCellValue(pc.gt2.getMaGV()); c1_2.setCellStyle(centerStyle);
                    Cell c2_2 = row2.createCell(2); c2_2.setCellValue(pc.gt2.getHoTen()); c2_2.setCellStyle(leftStyle);
                    Cell c3_2 = row2.createCell(3); c3_2.setCellValue(""); c3_2.setCellStyle(centerStyle);
                    Cell c4_2 = row2.createCell(4); c4_2.setCellValue("X"); c4_2.setCellStyle(centerStyle);
                    Cell c5_2 = row2.createCell(5); c5_2.setCellValue(pc.soPhong); c5_2.setCellStyle(centerStyle);
                }

                rowIdx++;
                Row footerRow = sheet.createRow(rowIdx);
                Cell footerCell = footerRow.createCell(0);
                String timeStr = new SimpleDateFormat("HH:mm:ss - dd/MM/yyyy").format(new Date());
                footerCell.setCellValue("Trên đây là danh sách phân công chính thức được in lúc " + timeStr + ".");
                
                CellStyle footerStyle = wb.createCellStyle();
                Font fFooter = wb.createFont();
                fFooter.setFontName("Times New Roman");
                fFooter.setFontHeightInPoints((short) 12);
                fFooter.setItalic(true);
                footerStyle.setFont(fFooter);
                footerCell.setCellStyle(footerStyle);
                sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 0, 5));

                sheet.setColumnWidth(0, 2000);
                sheet.setColumnWidth(1, 4000);
                sheet.setColumnWidth(2, 7000);
                sheet.setColumnWidth(3, 3500);
                sheet.setColumnWidth(4, 3500);
                sheet.setColumnWidth(5, 3000);
            }

            wb.write(baos);
        }
        
        return new ExcelFileData("DANHSACH_PHANCONG_Ca" + caThi + ".XLSX", baos.toByteArray());
    }

    private static ExcelFileData taoExcelGiamSat(List<GiamSatData> gsList, int caThi) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (Workbook wb = new XSSFWorkbook()) {
            final int ROWS_PER_SHEET = 24;
            int totalSheets = (gsList.size() + ROWS_PER_SHEET - 1) / ROWS_PER_SHEET;
            
            for (int sheetIdx = 0; sheetIdx < totalSheets; sheetIdx++) {
                Sheet sheet = wb.createSheet("GiamSat_" + (sheetIdx + 1));
                
                int startIdx = sheetIdx * ROWS_PER_SHEET;
                int endIdx = Math.min(startIdx + ROWS_PER_SHEET, gsList.size());
                
                String title = "DANH SÁCH GIÁM SÁT CA THI " + String.format("%02d", caThi) + 
                               " (Trang " + (sheetIdx + 1) + "/" + totalSheets + ")";
                taoHeaderChung(wb, sheet, 4, title);

                CellStyle headerStyle = createTableStyle(wb, true, true);
                CellStyle centerStyle = createTableStyle(wb, false, true);
                CellStyle leftStyle = createTableStyle(wb, false, false);

                Row r6 = sheet.createRow(6);
                String[] headers = {"STT", "Mã GV", "Họ và tên", "Phòng thi được giao"};
                for (int i = 0; i < headers.length; i++) {
                    Cell c = r6.createCell(i);
                    c.setCellValue(headers[i]);
                    c.setCellStyle(headerStyle);
                }

                int rowIdx = 7;
                int stt = 1;
                for (int i = startIdx; i < endIdx; i++) {
                    GiamSatData gs = gsList.get(i);
                    Row row = sheet.createRow(rowIdx++);
                    Cell c0 = row.createCell(0); c0.setCellValue(String.format("%02d", stt++)); c0.setCellStyle(centerStyle);
                    Cell c1 = row.createCell(1); c1.setCellValue(gs.cb.getMaGV()); c1.setCellStyle(centerStyle);
                    Cell c2 = row.createCell(2); c2.setCellValue(gs.cb.getHoTen()); c2.setCellStyle(leftStyle);
                    Cell c3 = row.createCell(3); c3.setCellValue(gs.phongTu); c3.setCellStyle(centerStyle);
                }

                rowIdx++;
                Row footerRow = sheet.createRow(rowIdx);
                Cell footerCell = footerRow.createCell(0);
                String timeStr = new SimpleDateFormat("HH:mm:ss - dd/MM/yyyy").format(new Date());
                footerCell.setCellValue("Trên đây là danh sách phân công chính thức được in lúc " + timeStr + ".");
                
                CellStyle footerStyle = wb.createCellStyle();
                Font fFooter = wb.createFont();
                fFooter.setFontName("Times New Roman");
                fFooter.setFontHeightInPoints((short) 12);
                fFooter.setItalic(true);
                footerStyle.setFont(fFooter);
                footerCell.setCellStyle(footerStyle);
                sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 0, 3));

                sheet.setColumnWidth(0, 2000);
                sheet.setColumnWidth(1, 4000);
                sheet.setColumnWidth(2, 7000);
                sheet.setColumnWidth(3, 5000);
            }

            wb.write(baos);
        }
        
        return new ExcelFileData("DANHSACH_GIAMSAT_Ca" + caThi + ".XLSX", baos.toByteArray());
    }

    private static class PhanCongData {
        String soPhong;
        CanBo gt1, gt2;
        public PhanCongData(String soPhong, CanBo gt1, CanBo gt2) {
            this.soPhong = soPhong;
            this.gt1 = gt1;
            this.gt2 = gt2;
        }
    }

    private static class GiamSatData {
        CanBo cb;
        String phongTu, phongDen;
        public GiamSatData(CanBo cb, String phongTu, String phongDen) {
            this.cb = cb;
            this.phongTu = phongTu;
            this.phongDen = phongDen;
        }
    }
}