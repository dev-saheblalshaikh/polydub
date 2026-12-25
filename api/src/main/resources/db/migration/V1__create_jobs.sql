CREATE TABLE jobs (
    id BINARY(16) NOT NULL,
    source_url VARCHAR(2048) NOT NULL,
    languages VARCHAR(255) NOT NULL,
    num_speakers INT NULL,
    status VARCHAR(16) NOT NULL,
    error VARCHAR(2000) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id)
);
