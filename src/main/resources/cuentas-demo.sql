CREATE TABLE `user` (
    email VARCHAR(254) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    phone_number VARCHAR(40) NOT NULL,
    address VARCHAR(255) NOT NULL,
    password VARCHAR(255) NOT NULL,
    rol VARCHAR(32) NOT NULL,
    created_at TIMESTAMP NOT NULL
);
