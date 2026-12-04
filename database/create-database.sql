-- Run once as MySQL root to create the application database and user.
CREATE DATABASE IF NOT EXISTS fwms CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'fwms'@'localhost' IDENTIFIED BY 'fwms_dev_2026';
GRANT ALL PRIVILEGES ON fwms.* TO 'fwms'@'localhost';
FLUSH PRIVILEGES;
