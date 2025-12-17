# H2 Database Migration

This branch contains a version of the project using H2 in-memory database instead of PostgreSQL.

## Changes Made

### 1. Dependencies (build.gradle)
- **Removed**: `org.postgresql:postgresql`
- **Added**: `com.h2database:h2`

### 2. Database Configuration (application.yaml)
- Changed datasource URL from PostgreSQL to H2: `jdbc:h2:mem:webauthndb`
- Updated driver class to `org.h2.Driver`
- Changed database platform to `org.hibernate.dialect.H2Dialect`
- Simplified credentials: username=`sa`, password=empty
- **Enabled H2 Console**: Accessible at `http://localhost:8081/h2-console`

### 3. Entity Adjustments (UserCredential.java)
- Removed PostgreSQL-specific `bytea` column definitions
- Updated LOB columns to use generic binary type compatible with H2

### 4. Docker Compose (compose.yml)
- Removed PostgreSQL service (no longer needed)
- Kept Redis service for session management

## Benefits of H2

1. **No External Database Required**: H2 runs in-memory, eliminating the need for a separate PostgreSQL container
2. **Faster Startup**: No wait time for database initialization
3. **Built-in Console**: Access the H2 console at `/h2-console` for debugging
4. **Perfect for Development**: Quick setup and teardown for testing
5. **Lightweight**: Reduced resource consumption

## Running the Application

### Prerequisites
- Only Redis is required now (for session management)

### Start Services
```bash
docker-compose up -d
```

This will only start Redis. The H2 database will automatically initialize when the application starts.

### Start Application
```bash
./gradlew bootRun
```

### Access H2 Console
1. Navigate to: `http://localhost:8081/h2-console`
2. Use the following settings:
   - **JDBC URL**: `jdbc:h2:mem:webauthndb`
   - **User Name**: `sa`
   - **Password**: (leave empty)

## Notes

- **Data Persistence**: H2 is configured as in-memory (`mem:`), so data is lost when the application stops
- For persistent H2 storage, change the URL to `jdbc:h2:file:./data/webauthndb`
- All WebAuthn functionality remains unchanged
- Redis is still used for challenge storage

## Switching Back to PostgreSQL

To switch back to PostgreSQL, checkout the main branch:
```bash
git checkout main
```

