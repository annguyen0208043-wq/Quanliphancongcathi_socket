package util;

import db.DatabaseConfig;
import model.CanBo;
import model.PhongThi;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileOutputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

public class PhanCongManager {

    public static String phanCongVaXuatFile(int n, int m, int caThi) {
        Connection conn = DatabaseConfig.getConnection();
        if (conn == null) return "Lỗi: Không kết nối được Database";

        if (m < 2 * n) {
            return "Lỗi: Số giám thị (" + m + ") không đủ cho " + n + " phòng thi (cần ít nhất " + (2 * n) + ")";
        }

        try {
            // 1. Lấy n phòng thi
            List<PhongThi> dsPhong = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT so_phong, dia_diem FROM phong_thi LIMIT " + n)) {
                while (rs.next()) {
                    dsPhong.add(new PhongThi(rs.getString("so_phong"), rs.getString("dia_diem")));
                }
            }

            if (dsPhong.size() < n) {
                return "Lỗi: Database chỉ có " + dsPhong.size() + " phòng thi, không đủ " + n;
            }

            // 2. Lấy m cán bộ
            List<CanBo> dsCanBo = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT ma_gv, ho_ten, ngay_sinh, don_vi FROM can_bo LIMIT " + m)) {
                while (rs.next()) {
                    dsCanBo.add(new CanBo(rs.getString("ma_gv"), rs.getString("ho_ten"), rs.getString("ngay_sinh"), rs.getString("don_vi")));
                }
            }

            if (dsCanBo.size() < m) {
                return "Lỗi: Database chỉ có " + dsCanBo.size() + " cán bộ, không đủ " + m;
            }

            // 3. Xây dựng danh sách cặp giám thị đã gặp nhau (trừ ca hiện tại ra nếu có)
            java.util.Set<String> alreadyMet = new java.util.HashSet<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT giam_thi_1, giam_thi_2 FROM phan_cong WHERE ca_thi != " + caThi)) {
                while (rs.next()) {
                    String g1 = rs.getString(1);
                    String g2 = rs.getString(2);
                    String pair = g1.compareTo(g2) < 0 ? (g1 + "-" + g2) : (g2 + "-" + g1);
                    alreadyMet.add(pair);
                }
            }

            // 4. Thuật toán tìm cặp ngẫu nhiên (Không đệ quy)
            boolean success = false;
            int MAX_TRIES = 2000;
            List<PhanCongData> pcList = new ArrayList<>();
            List<CanBo> dsGiamSat = new ArrayList<>();

            for (int tryCount = 0; tryCount < MAX_TRIES; tryCount++) {
                Collections.shuffle(dsCanBo);
                boolean[] used = new boolean[m];
                pcList.clear();
                dsGiamSat.clear();

                boolean validShuffle = true;
                for (int i = 0; i < n; i++) {
                    CanBo gt1 = null;
                    int idx1 = -1;
                    for (int j = 0; j < m; j++) {
                        if (!used[j]) { gt1 = dsCanBo.get(j); idx1 = j; break; }
                    }
                    if (gt1 == null) { validShuffle = false; break; }
                    used[idx1] = true;

                    CanBo gt2 = null;
                    int idx2 = -1;
                    for (int j = idx1 + 1; j < m; j++) {
                        if (!used[j]) {
                            CanBo candidate = dsCanBo.get(j);
                            String g1 = gt1.getMaGV();
                            String g2 = candidate.getMaGV();
                            String pairKey = g1.compareTo(g2) < 0 ? (g1 + "-" + g2) : (g2 + "-" + g1);
                            
                            if (!alreadyMet.contains(pairKey)) {
                                gt2 = candidate;
                                idx2 = j;
                                break;
                            }
                        }
                    }

                    if (gt2 == null) {
                        validShuffle = false;
                        break;
                    }
                    used[idx2] = true;

                    PhongThi pt = dsPhong.get(i);
                    pcList.add(new PhanCongData(pt.getSoPhong(), gt1, gt2));
                }

                if (validShuffle) {
                    success = true;
                    for (int j = 0; j < m; j++) {
                        if (!used[j]) dsGiamSat.add(dsCanBo.get(j));
                    }
                    break;
                }
            }

            if (!success) {
                return "Lỗi: Không thể tìm được tổ hợp phân công không trùng lặp (Đã thử " + MAX_TRIES + " lần). Hãy thử lại hoặc tăng số lượng cán bộ!";
            }

            // 5. Lưu phân công vào Database
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM phan_cong WHERE ca_thi = ?")) {
                ps.setInt(1, caThi);
                ps.executeUpdate();
            }

            String sqlInsertPC = "INSERT INTO phan_cong (ca_thi, so_phong, giam_thi_1, giam_thi_2) VALUES (?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(sqlInsertPC)) {
                for (PhanCongData pc : pcList) {
                    ps.setInt(1, caThi);
                    ps.setString(2, pc.soPhong);
                    ps.setString(3, pc.gt1.getMaGV());
                    ps.setString(4, pc.gt2.getMaGV());
                    ps.addBatch();
                }
                ps.executeBatch();
            }

            // 6. Phân công giám sát hành lang
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM giam_sat WHERE ca_thi = ?")) {
                ps.setInt(1, caThi);
                ps.executeUpdate();
            }

            List<GiamSatData> gsList = new ArrayList<>();
            if (!dsGiamSat.isEmpty()) {
                String sqlInsertGS = "INSERT INTO giam_sat (ca_thi, ma_gv, phong_tu, phong_den) VALUES (?, ?, ?, ?)";
                int k = dsGiamSat.size();
                try (PreparedStatement ps = conn.prepareStatement(sqlInsertGS)) {
                    for (int i = 0; i < k; i++) {
                        int startRoomIdx = (i * n) / k;
                        int endRoomIdx = ((i + 1) * n - 1) / k;
                        
                        String phongTu = dsPhong.get(startRoomIdx).getSoPhong();
                        String phongDen = dsPhong.get(endRoomIdx).getSoPhong();

                        CanBo gs = dsGiamSat.get(i);
                        ps.setInt(1, caThi);
                        ps.setString(2, gs.getMaGV());
                        ps.setString(3, phongTu);
                        ps.setString(4, phongDen);
                        ps.addBatch();

                        gsList.add(new GiamSatData(gs, phongTu, phongDen));
                    }
                    ps.executeBatch();
                }
            }

            // 5. Xuất file Excel với format đẹp
            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
            String fNamePC = "DANHSACH_PHANCONG_Ca" + caThi + "_" + timestamp + ".XLSX";
            String fNameGS = "DANHSACH_GIAMSAT_Ca" + caThi + "_" + timestamp + ".XLSX";
            
            xuatExcelPhanCong(pcList, caThi, fNamePC);
            xuatExcelGiamSat(gsList, caThi, fNameGS);

            return "Phân công thành công cho " + n + " phòng và " + m + " cán bộ!\nĐã xuất file:\n- " + fNamePC + "\n- " + fNameGS;

        } catch (Exception e) {
            e.printStackTrace();
            return "Lỗi trong quá trình phân công: " + e.getMessage();
        }
    }

    private static void taoHeaderChung(Workbook wb, Sheet sheet, int totalCols, String titleText) {
        // Styles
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

        // Row 0
        Row r0 = sheet.createRow(0);
        Cell c0 = r0.createCell(0);
        c0.setCellValue("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM");
        c0.setCellStyle(titleQuocHieuStyle);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, totalCols - 1));

        // Row 1
        Row r1 = sheet.createRow(1);
        Cell c1 = r1.createCell(0);
        c1.setCellValue("Độc lập - Tự do - Hạnh phúc");
        c1.setCellStyle(titleQuocHieuStyle);
        sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, totalCols - 1));

        // Row 2
        Row r2 = sheet.createRow(2);
        Cell c2 = r2.createCell(0);
        String dateStr = new SimpleDateFormat("dd").format(new Date());
        String monthStr = new SimpleDateFormat("MM").format(new Date());
        String yearStr = new SimpleDateFormat("yyyy").format(new Date());
        c2.setCellValue("Đà Nẵng, ngày " + dateStr + " tháng " + monthStr + " năm " + yearStr);
        c2.setCellStyle(titleDateStyle);
        sheet.addMergedRegion(new CellRangeAddress(2, 2, 0, totalCols - 1));

        // Row 4 (Title)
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

    private static void xuatExcelPhanCong(List<PhanCongData> pcList, int caThi, String fileName) throws Exception {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("PhanCong");
            
            // Header chung
            String title = "DANH SÁCH PHÂN CÔNG CA THI " + String.format("%02d", caThi);
            taoHeaderChung(wb, sheet, 6, title);

            // Table Styles
            CellStyle headerStyle = createTableStyle(wb, true, true);
            CellStyle centerStyle = createTableStyle(wb, false, true);
            CellStyle leftStyle = createTableStyle(wb, false, false);

            // Table Headers (Row 6, 7)
            Row r6 = sheet.createRow(6);
            Row r7 = sheet.createRow(7);
            
            // Fill headers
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
            for (PhanCongData pc : pcList) {
                // Dòng Giám thị 1
                Row row1 = sheet.createRow(rowIdx++);
                Cell c0_1 = row1.createCell(0); c0_1.setCellValue(String.format("%02d", stt++)); c0_1.setCellStyle(centerStyle);
                Cell c1_1 = row1.createCell(1); c1_1.setCellValue(pc.gt1.getMaGV()); c1_1.setCellStyle(centerStyle);
                Cell c2_1 = row1.createCell(2); c2_1.setCellValue(pc.gt1.getHoTen()); c2_1.setCellStyle(leftStyle);
                Cell c3_1 = row1.createCell(3); c3_1.setCellValue("X"); c3_1.setCellStyle(centerStyle);
                Cell c4_1 = row1.createCell(4); c4_1.setCellValue(""); c4_1.setCellStyle(centerStyle);
                Cell c5_1 = row1.createCell(5); c5_1.setCellValue(pc.soPhong); c5_1.setCellStyle(centerStyle);

                // Dòng Giám thị 2
                Row row2 = sheet.createRow(rowIdx++);
                Cell c0_2 = row2.createCell(0); c0_2.setCellValue(String.format("%02d", stt++)); c0_2.setCellStyle(centerStyle);
                Cell c1_2 = row2.createCell(1); c1_2.setCellValue(pc.gt2.getMaGV()); c1_2.setCellStyle(centerStyle);
                Cell c2_2 = row2.createCell(2); c2_2.setCellValue(pc.gt2.getHoTen()); c2_2.setCellStyle(leftStyle);
                Cell c3_2 = row2.createCell(3); c3_2.setCellValue(""); c3_2.setCellStyle(centerStyle);
                Cell c4_2 = row2.createCell(4); c4_2.setCellValue("X"); c4_2.setCellStyle(centerStyle);
                Cell c5_2 = row2.createCell(5); c5_2.setCellValue(pc.soPhong); c5_2.setCellStyle(centerStyle);
            }

            // Footer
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

            // Auto-size columns
            sheet.setColumnWidth(0, 2000);
            sheet.setColumnWidth(1, 4000);
            sheet.setColumnWidth(2, 7000);
            sheet.setColumnWidth(3, 3500);
            sheet.setColumnWidth(4, 3500);
            sheet.setColumnWidth(5, 3000);

            try (FileOutputStream fos = new FileOutputStream(fileName)) {
                wb.write(fos);
            }
        }
    }

    private static void xuatExcelGiamSat(List<GiamSatData> gsList, int caThi, String fileName) throws Exception {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("GiamSat");
            
            String title = "DANH SÁCH GIÁM SÁT CA THI " + String.format("%02d", caThi);
            taoHeaderChung(wb, sheet, 4, title);

            CellStyle headerStyle = createTableStyle(wb, true, true);
            CellStyle centerStyle = createTableStyle(wb, false, true);
            CellStyle leftStyle = createTableStyle(wb, false, false);

            // Headers
            Row r6 = sheet.createRow(6);
            String[] headers = {"STT", "Mã GV", "Họ và tên", "Phòng thi được giám sát"};
            for (int i = 0; i < headers.length; i++) {
                Cell c = r6.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(headerStyle);
            }

            int rowIdx = 7;
            int stt = 1;
            for (GiamSatData gs : gsList) {
                Row row = sheet.createRow(rowIdx++);
                Cell c0 = row.createCell(0); c0.setCellValue(String.format("%02d", stt++)); c0.setCellStyle(centerStyle);
                Cell c1 = row.createCell(1); c1.setCellValue(gs.cb.getMaGV()); c1.setCellStyle(centerStyle);
                Cell c2 = row.createCell(2); c2.setCellValue(gs.cb.getHoTen()); c2.setCellStyle(leftStyle);
                
                String range = gs.phongTu.equals(gs.phongDen) ? gs.phongTu : "Từ " + gs.phongTu + " đến " + gs.phongDen;
                Cell c3 = row.createCell(3); c3.setCellValue(range); c3.setCellStyle(centerStyle);
            }

            // Footer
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
            sheet.setColumnWidth(3, 8000);

            try (FileOutputStream fos = new FileOutputStream(fileName)) {
                wb.write(fos);
            }
        }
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
