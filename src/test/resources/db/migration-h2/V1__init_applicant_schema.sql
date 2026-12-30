CREATE TABLE applicants (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    date_of_birth DATE NOT NULL,
    national_id VARCHAR(20) NOT NULL,
    email VARCHAR(150) NOT NULL,
    phone_number VARCHAR(15) NOT NULL,
    address VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_applicants_user_id UNIQUE (user_id),
    CONSTRAINT uk_applicants_national_id UNIQUE (national_id)
);

CREATE INDEX idx_applicants_email ON applicants(email);
