-- =====================================================
--  Blood Bank Management : database schema + sample data
--  Run once:  mysql -u root -p < database/schema.sql
-- =====================================================
DROP DATABASE IF EXISTS bloodbank;
CREATE DATABASE bloodbank CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE bloodbank;

-- Staff who can sign in to the web app
CREATE TABLE admins (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(50) NOT NULL UNIQUE,
    password_hash CHAR(64)    NOT NULL
);

-- People who donate blood
CREATE TABLE donors (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(60) NOT NULL,
    age           INT         NOT NULL CHECK (age BETWEEN 18 AND 65),
    gender        ENUM('Male','Female','Other') NOT NULL,
    blood_group   ENUM('A+','A-','B+','B-','AB+','AB-','O+','O-') NOT NULL,
    phone         CHAR(10)    NOT NULL,
    city          VARCHAR(50) NOT NULL,
    last_donation DATE        NULL,
    created_at    TIMESTAMP   DEFAULT CURRENT_TIMESTAMP
);

-- Every donation that has been collected
CREATE TABLE donations (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    donor_id      INT  NOT NULL,
    blood_group   ENUM('A+','A-','B+','B-','AB+','AB-','O+','O-') NOT NULL,
    units         INT  NOT NULL DEFAULT 1,
    donation_date DATE NOT NULL,
    FOREIGN KEY (donor_id) REFERENCES donors(id) ON DELETE CASCADE
);

-- Units currently on the shelf, one row per blood group
CREATE TABLE blood_stock (
    blood_group ENUM('A+','A-','B+','B-','AB+','AB-','O+','O-') PRIMARY KEY,
    units       INT NOT NULL DEFAULT 0 CHECK (units >= 0)
);

-- Blood requests from hospitals / patients
CREATE TABLE requests (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    patient_name  VARCHAR(60) NOT NULL,
    hospital      VARCHAR(80) NOT NULL,
    blood_group   ENUM('A+','A-','B+','B-','AB+','AB-','O+','O-') NOT NULL,
    units         INT         NOT NULL,
    contact       CHAR(10)    NOT NULL,
    urgency       ENUM('Normal','Urgent','Critical') NOT NULL DEFAULT 'Normal',
    status        ENUM('Pending','Approved','Rejected') NOT NULL DEFAULT 'Pending',
    requested_at  TIMESTAMP   DEFAULT CURRENT_TIMESTAMP
);

-- ---------------- sample data ----------------
-- login: admin / admin123
INSERT INTO admins (username, password_hash) VALUES ('admin', SHA2('admin123', 256));

INSERT INTO blood_stock (blood_group, units) VALUES
 ('A+',24), ('A-',6), ('B+',18), ('B-',4), ('AB+',12), ('AB-',3), ('O+',32), ('O-',7);

INSERT INTO donors (name, age, gender, blood_group, phone, city, last_donation) VALUES
 ('Arjun Kumar',      28, 'Male',   'B+',  '98400145', 'Chennai',    '2026-05-14'),
 ('Priya Sharma',     25, 'Female', 'O+',  '98413456', 'Chennai',    '2026-04-02'),
 ('Karthik Raj',      34, 'Male',   'A+',  '98234567', 'Coimbatore', '2026-06-21'),
 ('Divya Lakshmi',    30, 'Female', 'AB+', '943345678', 'Madurai',    '2026-03-09'),
 ('Mohammed Faizal',  41, 'Male',   'O-',  '984445678', 'Chennai',    '2026-05-30'),
 ('Sneha Reddy',      27, 'Female', 'A-',  '98455670', 'Trichy',     '2026-02-18'),
 ('Vignesh S',        22, 'Male',   'B-',  '98466901', 'Salem',      '2026-06-05'),
 ('Ananya Iyer',      33, 'Female', 'AB-', '98489012', 'Chennai',    '2026-04-25');

INSERT INTO donations (donor_id, blood_group, units, donation_date) VALUES
 (1, 'B+',  1, '2026-05-14'),
 (2, 'O+',  1, '2026-04-02'),
 (3, 'A+',  1, '2026-06-21'),
 (4, 'AB+', 1, '2026-03-09'),
 (5, 'O-',  1, '2026-05-30'),
 (6, 'A-',  1, '2026-02-18'),
 (7, 'B-',  1, '2026-06-05'),
 (8, 'AB-', 1, '2026-04-25');

INSERT INTO requests (patient_name, hospital, blood_group, units, contact, urgency, status) VALUES
 ('Ramesh Babu', 'Apollo Hospitals, Greams Road', 'O-',  3, '98765011', 'Critical', 'Pending'),
 ('Lakshmi Devi','Government General Hospital',   'B+',  2, '98750022', 'Urgent',   'Pending'),
 ('Kavya Nair',  'MIOT International',            'A-',  4, '987500033', 'Urgent',   'Pending'),
 ('Suresh Kumar','Fortis Malar Hospital',         'O+',  2, '98650044', 'Normal',   'Approved'),
 ('Meena R',     'Kauvery Hospital',              'AB+', 1, '987600055', 'Normal',   'Rejected');
