package model;

/**
 * Model: Cán bộ coi thi
 */
public class CanBo {
    private int    id;
    private String maGV;
    private String hoTen;
    private String ngaySinh;
    private String donVi;

    public CanBo() {}

    public CanBo(String maGV, String hoTen, String ngaySinh, String donVi) {
        this.maGV      = maGV;
        this.hoTen     = hoTen;
        this.ngaySinh  = ngaySinh;
        this.donVi     = donVi;
    }

    // Getters / Setters
    public int    getId()        { return id; }
    public void   setId(int id)  { this.id = id; }

    public String getMaGV()             { return maGV; }
    public void   setMaGV(String maGV)  { this.maGV = maGV; }

    public String getHoTen()              { return hoTen; }
    public void   setHoTen(String hoTen)  { this.hoTen = hoTen; }

    public String getNgaySinh()                 { return ngaySinh; }
    public void   setNgaySinh(String ngaySinh)  { this.ngaySinh = ngaySinh; }

    public String getDonVi()              { return donVi; }
    public void   setDonVi(String donVi)  { this.donVi = donVi; }

    @Override
    public String toString() {
        return "[" + maGV + "] " + hoTen + " | " + ngaySinh + " | " + donVi;
    }

    /** Chuyển thành JSON để gửi qua WebSocket */
    public String toJson() {
        return String.format(
            "{\"maGV\":\"%s\",\"hoTen\":\"%s\",\"ngaySinh\":\"%s\",\"donVi\":\"%s\"}",
            maGV, hoTen, ngaySinh, donVi
        );
    }
}
