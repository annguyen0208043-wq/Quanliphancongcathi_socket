-- ============================================================
-- SCHEMA: Hệ thống Phân công Cán bộ Coi thi
-- Chạy file này trước trong MySQL Workbench hoặc terminal:
--   mysql -u root -p < sql/schema.sql
-- ============================================================

CREATE DATABASE IF NOT EXISTS phanthi
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE phanthi;

-- Bảng cán bộ coi thi
CREATE TABLE IF NOT EXISTS can_bo (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    ma_gv       VARCHAR(20)  NOT NULL UNIQUE,
    ho_ten      VARCHAR(100) NOT NULL,
    ngay_sinh   VARCHAR(20),
    don_vi      VARCHAR(200),
    created_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Bảng phòng thi
CREATE TABLE IF NOT EXISTS phong_thi (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    so_phong    VARCHAR(20)  NOT NULL UNIQUE,
    dia_diem    VARCHAR(100),
    created_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Bảng phân công (giám thị)
CREATE TABLE IF NOT EXISTS phan_cong (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    ca_thi      INT NOT NULL,
    so_phong    VARCHAR(20) NOT NULL,
    giam_thi_1  VARCHAR(20),
    giam_thi_2  VARCHAR(20),
    created_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (so_phong)   REFERENCES phong_thi(so_phong),
    FOREIGN KEY (giam_thi_1) REFERENCES can_bo(ma_gv),
    FOREIGN KEY (giam_thi_2) REFERENCES can_bo(ma_gv)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Bảng giám sát hành lang
CREATE TABLE IF NOT EXISTS giam_sat (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    ca_thi      INT NOT NULL,
    ma_gv       VARCHAR(20) NOT NULL,
    phong_tu    VARCHAR(20),
    phong_den   VARCHAR(20),
    created_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (ma_gv) REFERENCES can_bo(ma_gv)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Xem dữ liệu test
-- SELECT * FROM can_bo LIMIT 10;
-- SELECT * FROM phong_thi;
-- SELECT * FROM phan_cong;
