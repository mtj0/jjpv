-- Database Initialization Script for JJPv Long Term Cache (LTC)
-- Database Type: PostgreSQL

CREATE SCHEMA IF NOT EXISTS ltc;

CREATE TABLE IF NOT EXISTS ltc.longtermcache (
    uri TEXT PRIMARY KEY,
    content BYTEA,
    created TIMESTAMP,
    accessed TIMESTAMP
);

-- Optional: Create a user and database if starting from scratch
-- CREATE USER ltc WITH PASSWORD 'ltc';
-- CREATE DATABASE ltc OWNER ltc;
