
CREATE TABLE IF NOT EXISTS user_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    keycloak_user_id VARCHAR(255) NOT NULL,
    yandex_user_id VARCHAR(255) UNIQUE NOT NULL,
    email VARCHAR(255),
    first_name VARCHAR(100),
    last_name VARCHAR(100),
    display_name VARCHAR(255),
    avatar_url TEXT,
    phone_number VARCHAR(50),
    birthdate DATE,
    gender VARCHAR(20),
    raw_profile_data JSONB,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_user_profiles_keycloak_user_id ON user_profiles(keycloak_user_id);
CREATE INDEX IF NOT EXISTS idx_user_profiles_yandex_user_id ON user_profiles(yandex_user_id);
CREATE INDEX IF NOT EXISTS idx_user_profiles_email ON user_profiles(email);

CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ language 'plpgsql';

DROP TRIGGER IF EXISTS update_user_profiles_updated_at ON user_profiles;
CREATE TRIGGER update_user_profiles_updated_at
    BEFORE UPDATE ON user_profiles
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

-- Grant necessary permissions to keycloak_user (adjust as needed)
-- GRANT SELECT, INSERT, UPDATE, DELETE ON user_profiles TO keycloak_user;

-- Insert sample data for testing (optional, comment out in production)
-- INSERT INTO user_profiles (keycloak_user_id, yandex_user_id, email, first_name, last_name)
-- VALUES 
--   ('test-user-1', 'yandex-test-1', 'test1@example.com', 'John', 'Doe'),
--   ('test-user-2', 'yandex-test-2', 'test2@example.com', 'Jane', 'Smith')
-- ON CONFLICT (yandex_user_id) DO NOTHING;