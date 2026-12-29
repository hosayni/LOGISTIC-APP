-- Script d'initialisation PostgreSQL global pour SmartLogistics
-- Crée les bases de données dédiées par microservice (pattern Database per Service)

SELECT 'CREATE DATABASE client_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'client_db')\gexec

SELECT 'CREATE DATABASE shipment_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'shipment_db')\gexec

SELECT 'CREATE DATABASE vehicle_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'vehicle_db')\gexec

SELECT 'CREATE DATABASE driver_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'driver_db')\gexec

SELECT 'CREATE DATABASE billing_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'billing_db')\gexec

SELECT 'CREATE DATABASE tracking_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'tracking_db')\gexec
