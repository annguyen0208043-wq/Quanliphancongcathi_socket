package model;

/**
 * Model: Phòng thi
 */
public class PhongThi {
    private int    id;
    private String soPhong;
    private String diaDiem;

    public PhongThi() {}

    public PhongThi(String soPhong, String diaDiem) {
        this.soPhong = soPhong;
        this.diaDiem = diaDiem;
    }

    public int    getId()               { return id; }
    public void   setId(int id)         { this.id = id; }

    public String getSoPhong()                { return soPhong; }
    public void   setSoPhong(String soPhong)  { this.soPhong = soPhong; }

    public String getDiaDiem()                { return diaDiem; }
    public void   setDiaDiem(String diaDiem)  { this.diaDiem = diaDiem; }

    @Override
    public String toString() {
        return "Phòng " + soPhong + " (" + diaDiem + ")";
    }

    public String toJson() {
        return String.format(
            "{\"soPhong\":\"%s\",\"diaDiem\":\"%s\"}",
            soPhong, diaDiem
        );
    }
}
