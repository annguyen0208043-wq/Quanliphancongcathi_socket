# Dự án PhangThi – WebSocket + MySQL + Java thuần

## Cấu trúc thư mục

```
phanthi_ws/
├── src/
│   ├── db/
│   │   └── DatabaseConfig.java      ← Kết nối MySQL
│   ├── model/
│   │   ├── CanBo.java               ← Model cán bộ
│   │   └── PhongThi.java            ← Model phòng thi
│   ├── util/
│   │   └── ExcelReader.java         ← Đọc .xlsx → MySQL
│   ├── server/
│   │   └── PhangThiServer.java      ← WebSocket Server
│   └── client/
│       └── PhangThiClient.java      ← WebSocket Client
├── lib/                             ← Đặt tất cả file .jar vào đây
├── data/                            ← Đặt file .xlsx vào đây
├── sql/
│   └── schema.sql                   ← Tạo bảng MySQL
├── out/                             ← File .class sau khi compile (tự tạo)
├── build.bat                        ← Compile tất cả
├── run_server.bat                   ← Chạy Server
├── run_client.bat                   ← Chạy Client
└── run_import.bat                   ← Import Excel → MySQL
```

---

## BƯỚC 1 – Tải JAR về (bắt buộc)

Tải về và đặt vào thư mục `lib/`:

### 1. Java WebSocket
🔗 https://github.com/TooTallNate/Java-WebSocket/releases
- File: `Java-WebSocket-1.5.6.jar`  → đổi tên thành `java_websocket.jar`

### 2. MySQL Connector/J
🔗 https://dev.mysql.com/downloads/connector/j/
- Chọn Platform Independent → tải .zip
- Lấy file: `mysql-connector-j-8.x.x.jar` → đổi tên thành `mysql-connector-j.jar`

### 3. Apache POI (đọc .xlsx)
🔗 https://poi.apache.org/download.html
Tải bản binary .zip, lấy các file:
- `poi-5.2.5.jar`
- `poi-ooxml-5.2.5.jar`
- `commons-collections4-4.4.jar`
- `xmlbeans-5.1.1.jar`
- `commons-compress-1.24.0.jar`
- `commons-io-2.15.1.jar`

### 4. SLF4J (logging)
🔗 https://www.slf4j.org/download.html
- `slf4j-api-2.0.9.jar`
- `slf4j-simple-2.0.9.jar`

### 5. Log4j (nếu báo lỗi thiếu)
🔗 https://logging.apache.org/log4j/2.x/download.html
- `log4j-api-2.21.1.jar`

---

## BƯỚC 2 – Tạo Database MySQL

Mở MySQL Workbench hoặc terminal, chạy:
```sql
-- Cách 1: Copy nội dung file sql/schema.sql và paste vào Workbench

-- Cách 2: Dùng terminal
mysql -u root -p < sql/schema.sql
```

---

## BƯỚC 3 – Cấu hình kết nối

Mở file `src/db/DatabaseConfig.java`, chỉnh:
```java
private static final String HOST     = "localhost";   // IP máy có MySQL
private static final String USERNAME = "root";
private static final String PASSWORD = "matkhau_cua_ban";  // ← đổi ở đây
```

---

## BƯỚC 4 – Đặt file Excel

Đặt file `.xlsx` thầy cho vào thư mục `data/`:
```
data/
└── CANBOCOITHI.xlsx
```

Nếu file có tên khác, truyền vào khi chạy:
```
run_import.bat data\TenFileKhac.xlsx
```

---

## BƯỚC 5 – Compile

```bat
build.bat
```

---

## BƯỚC 6 – Import Excel vào MySQL (chạy 1 lần)

```bat
run_import.bat
```

Kiểm tra trong MySQL:
```sql
USE phanthi;
SELECT COUNT(*) FROM can_bo;
SELECT COUNT(*) FROM phong_thi;
```

---

## BƯỚC 7 – Chạy Server (máy bạn)

```bat
run_server.bat
```

Màn hình hiện IP → **ghi lại IP này** và gửi cho bạn.

---

## BƯỚC 8 – Chạy Client (máy bạn bè)

**Cách 1:** Chạy bat rồi nhập IP
```bat
run_client.bat
→ Nhap IP may SERVER: 192.168.1.xxx
```

**Cách 2:** Truyền IP trực tiếp
```bat
run_client.bat 192.168.1.100
```

---

## CÁC LỆNH CLIENT

| Lệnh | Kết quả |
|------|---------|
| `PING` | Server trả về `PONG` |
| `GET_CANBO` | Danh sách cán bộ (JSON) |
| `GET_PHONG` | Danh sách phòng thi (JSON) |
| `GET_PHANCONG:1` | Phân công ca 1 |
| `GET_PHANCONG:2` | Phân công ca 2 |
| `exit` | Thoát client |

---

## XỬ LÝ LỖI THƯỜNG GẶP

### ❌ "Không tìm thấy MySQL Driver"
→ Kiểm tra `mysql-connector-j.jar` đã có trong `lib/` chưa

### ❌ "Connection refused" khi client kết nối
→ 1. Server đã chạy chưa?
→ 2. IP có đúng không? Chạy `ipconfig` trên máy server để lấy IP
→ 3. Cùng mạng WiFi chưa? (quan trọng nhất)
→ 4. Tắt Firewall Windows tạm thời hoặc thêm exception cho port 8887

### ❌ Firewall chặn port 8887
Mở PowerShell với quyền Admin:
```powershell
netsh advfirewall firewall add rule name="PhangThi WebSocket" dir=in action=allow protocol=TCP localport=8887
```

### ❌ Lỗi đọc Excel "NoClassDefFoundError: poi"
→ Thiếu JAR POI trong `lib/`. Tải đủ 6 file JAR ở Bước 1 mục 3

### ❌ Lỗi "Column index... not found" khi đọc Excel
→ Mở `ExcelReader.java`, điều chỉnh các hằng số cột cho đúng với file thầy:
```java
private static final int CB_COL_MAGV     = 1;  // cột B (0-indexed)
private static final int CB_COL_HOTEN    = 2;  // cột C
private static final int CB_COL_NGAYSINH = 3;  // cột D
private static final int CB_COL_DONVI    = 4;  // cột E
```

---

## KIỂM TRA NHANH TRONG VS CODE

Cài extension: **Extension Pack for Java** (Microsoft)

Sau đó có thể chạy thẳng từ file `.java` bằng nút ▶ Run.
"# Quanliphancongcathi_socket" 
