CREATE TABLE IF NOT EXISTS accounts (id VARCHAR(36) PRIMARY KEY,email VARCHAR(254) NOT NULL UNIQUE,password_hash VARCHAR(200) NOT NULL);
CREATE TABLE IF NOT EXISTS releases (id VARCHAR(36) PRIMARY KEY,account_id VARCHAR(36) NOT NULL REFERENCES accounts(id),name VARCHAR(100) NOT NULL,release_version VARCHAR(30) NOT NULL,summary VARCHAR(400) NOT NULL,checklist CLOB NOT NULL,state VARCHAR(20) NOT NULL,revision BIGINT NOT NULL,created BIGINT NOT NULL,UNIQUE(account_id,release_version));
CREATE TABLE IF NOT EXISTS events (id VARCHAR(36) PRIMARY KEY,release_id VARCHAR(36) NOT NULL REFERENCES releases(id),state VARCHAR(20) NOT NULL,note VARCHAR(1000) NOT NULL,revision BIGINT NOT NULL,request_id VARCHAR(36),fingerprint VARCHAR(64),created BIGINT NOT NULL,UNIQUE(release_id,request_id));
CREATE INDEX IF NOT EXISTS releases_owner ON releases(account_id);
CREATE INDEX IF NOT EXISTS events_release ON events(release_id,revision);
