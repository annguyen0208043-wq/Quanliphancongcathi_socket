package util;

import db.DatabaseConfig;
import model.CanBo;
import model.PhongThi;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * ExcelReader - Đọc file .xlsx và lưu vào MySQL
 * ------------------------------------------------
 * File .xlsx cần có 2 sheet:
 *   Sheet 0: Danh sách cán bộ  → cột: TT | Mã GV | Họ Tên | Ngày sinh | Đơn vị
 *   Sheet 1: Danh sách phòng   → cột: STT | Phòng thi | Ghi chú (địa điểm)
 *
 * Thư viện cần: apache-poi (đặt trong lib/)
 *   - poi-5.x.x.jar
 *   - poi-ooxml-5.x.x.jar
 *   - commons-collections4-4.x.jar
 *   - xmlbeans-5.x.x.jar
 */
public class ExcelReader {

    // ── Chỉnh index cột theo file thực tế ──────────────────────
    // Sheet cán bộ: TT=0, MaGV=1, HoTen=2, NgaySinh=3, DonVi=4
    private static final int CB_COL_MAGV      = 1;
    private static final int CB_COL_HOTEN     = 2;
    private static final int CB_COL_NGAYSINH  = 3;
    private static final int CB_COL_DONVI     = 4;

    // Sheet phòng thi: STT=0, SoPhong=1, DiaDiem=2
    private static final int PT_COL_SOPHONG   = 1;
    private static final int PT_COL_DIADIEM   = 2;
    // ────────────────────────────────────────────────────────────

    /**
     * Đọc toàn bộ file Excel và lưu vào MySQL
     * @param filePath đường dẫn file .xlsx (vd: "data/CANBOCOITHI.xlsx")
     */
    public static void docVaLuuExcel(String filePath) {
        System.out.println("[Excel] Đọc file: " + filePath);

        try (FileInputStream fis      = new FileInputStream(new File(filePath));
             Workbook         workbook = new XSSFWorkbook(fis)) {

            int soSheet = workbook.getNumberOfSheets();
            System.out.println("[Excel] File có " + soSheet + " sheet");

            // ── Sheet 0: Cán bộ ──
            if (soSheet >= 1) {
                Sheet sheetCanBo = workbook.getSheetAt(0);
                System.out.println("[Excel] Đọc sheet cán bộ: " + sheetCanBo.getSheetName());
                List<CanBo> dsCanBo = docSheetCanBo(sheetCanBo);
                luuCanBoVaoDB(dsCanBo);
            }

            // ── Sheet 1: Phòng thi ──
            if (soSheet >= 2) {
                Sheet sheetPhong = workbook.getSheetAt(1);
                System.out.println("[Excel] Đọc sheet phòng thi: " + sheetPhong.getSheetName());
                List<PhongThi> dsPhong = docSheetPhongThi(sheetPhong);
                luuPhongThiVaoDB(dsPhong);
            }

            System.out.println("[Excel] ✅ Hoàn thành đọc và lưu Excel vào MySQL");

        } catch (IOException e) {
            System.err.println("[Excel] Lỗi đọc file: " + e.getMessage());
            System.err.println("        → Kiểm tra đường dẫn file và thư viện POI trong lib/");
            e.printStackTrace();
        }
    }

    // ────────────────────────────────────────────────────────────
    // ĐỌC SHEET CÁN BỘ
    // ────────────────────────────────────────────────────────────
    private static List<CanBo> docSheetCanBo(Sheet sheet) {
        List<CanBo> danhSach = new ArrayList<>();
        boolean skipHeader = true;

        for (Row row : sheet) {
            // Bỏ qua dòng tiêu đề
            if (skipHeader) {
                skipHeader = false;
                continue;
            }
            // Bỏ qua dòng trống
            if (isRowEmpty(row)) continue;

            try {
                String maGV     = getCellString(row, CB_COL_MAGV);
                String hoTen    = getCellString(row, CB_COL_HOTEN);
                String ngaySinh = getCellString(row, CB_COL_NGAYSINH);
                String donVi    = getCellString(row, CB_COL_DONVI);

                if (maGV.isEmpty() || hoTen.isEmpty()) continue;

                CanBo cb = new CanBo(maGV, hoTen, ngaySinh, donVi);
                danhSach.add(cb);

            } catch (Exception e) {
                System.err.println("[Excel] Bỏ qua dòng lỗi " + row.getRowNum() + ": " + e.getMessage());
            }
        }

        System.out.println("[Excel] Đọc được " + danhSach.size() + " cán bộ");
        return danhSach;
    }

    // ────────────────────────────────────────────────────────────
    // ĐỌC SHEET PHÒNG THI
    // ────────────────────────────────────────────────────────────
    private static List<PhongThi> docSheetPhongThi(Sheet sheet) {
        List<PhongThi> danhSach = new ArrayList<>();
        boolean skipHeader = true;

        for (Row row : sheet) {
            if (skipHeader) {
                skipHeader = false;
                continue;
            }
            if (isRowEmpty(row)) continue;

            try {
                String soPhong = getCellString(row, PT_COL_SOPHONG);
                String diaDiem = getCellString(row, PT_COL_DIADIEM);

                if (soPhong.isEmpty()) continue;

                danhSach.add(new PhongThi(soPhong, diaDiem));

            } catch (Exception e) {
                System.err.println("[Excel] Bỏ qua dòng lỗi " + row.getRowNum() + ": " + e.getMessage());
            }
        }

        System.out.println("[Excel] Đọc được " + danhSach.size() + " phòng thi");
        return danhSach;
    }

    // ────────────────────────────────────────────────────────────
    // LƯU CÁN BỘ VÀO MYSQL
    // ────────────────────────────────────────────────────────────
    private static void luuCanBoVaoDB(List<CanBo> danhSach) {
        String sql = "INSERT INTO can_bo (ma_gv, ho_ten, ngay_sinh, don_vi) VALUES (?, ?, ?, ?)"
                   + " ON DUPLICATE KEY UPDATE ho_ten=VALUES(ho_ten), ngay_sinh=VALUES(ngay_sinh), don_vi=VALUES(don_vi)";

        Connection conn = DatabaseConfig.getConnection();
        if (conn == null) return;

        int dem = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (CanBo cb : danhSach) {
                ps.setString(1, cb.getMaGV());
                ps.setString(2, cb.getHoTen());
                ps.setString(3, cb.getNgaySinh());
                ps.setString(4, cb.getDonVi());
                ps.addBatch();
                dem++;

                // Chạy batch mỗi 50 bản ghi
                if (dem % 50 == 0) ps.executeBatch();
            }
            ps.executeBatch();  // chạy phần còn lại
            System.out.println("[DB] Đã lưu " + dem + " cán bộ vào MySQL ✅");

        } catch (SQLException e) {
            System.err.println("[DB] Lỗi lưu cán bộ: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // ────────────────────────────────────────────────────────────
    // LƯU PHÒNG THI VÀO MYSQL
    // ────────────────────────────────────────────────────────────
    private static void luuPhongThiVaoDB(List<PhongThi> danhSach) {
        String sql = "INSERT INTO phong_thi (so_phong, dia_diem) VALUES (?, ?)"
                   + " ON DUPLICATE KEY UPDATE dia_diem=VALUES(dia_diem)";

        Connection conn = DatabaseConfig.getConnection();
        if (conn == null) return;

        int dem = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (PhongThi pt : danhSach) {
                ps.setString(1, pt.getSoPhong());
                ps.setString(2, pt.getDiaDiem());
                ps.addBatch();
                dem++;
            }
            ps.executeBatch();
            System.out.println("[DB] Đã lưu " + dem + " phòng thi vào MySQL ✅");

        } catch (SQLException e) {
            System.err.println("[DB] Lỗi lưu phòng thi: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // ────────────────────────────────────────────────────────────
    // HELPER: đọc ô cell thành String (xử lý cả số, text, ngày)
    // ────────────────────────────────────────────────────────────
    private static String getCellString(Row row, int colIndex) {
        Cell cell = row.getCell(colIndex);
        if (cell == null) return "";

        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue().trim();

            case NUMERIC:
                // Kiểm tra xem có phải định dạng ngày không
                if (DateUtil.isCellDateFormatted(cell)) {
                    java.util.Date date = cell.getDateCellValue();
                    java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd/MM/yyyy");
                    return sdf.format(date);
                }
                // Là số nguyên (mã GV, số phòng)
                double d = cell.getNumericCellValue();
                if (d == Math.floor(d)) {
                    return String.valueOf((long) d);
                }
                return String.valueOf(d);

            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());

            case FORMULA:
                try {
                    return cell.getStringCellValue().trim();
                } catch (Exception e) {
                    return String.valueOf(cell.getNumericCellValue());
                }

            default:
                return "";
        }
    }

    private static boolean isRowEmpty(Row row) {
        if (row == null) return true;
        for (Cell cell : row) {
            if (cell != null && cell.getCellType() != CellType.BLANK) {
                String val = getCellString(row, cell.getColumnIndex());
                if (!val.isEmpty()) return false;
            }
        }
        return true;
    }

    // Test chạy thử đứng độc lập
    public static void main(String[] args) {
        String filePath = args.length > 0 ? args[0] : "data/CANBOCOITHI.xlsx";
        docVaLuuExcel(filePath);
    }
}
