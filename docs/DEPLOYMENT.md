# PrintMate — Production Deployment Guide

## 1. System Requirements & Prerequisites

For a production deployment in a shop environment or university laboratory:
- **Operating System**: Linux (Ubuntu 22.04 LTS / Debian 12 / RHEL 9) or Windows Server.
- **CPU / RAM**: Minimum 2 vCPU, 4 GB RAM (8 GB recommended for concurrent PDF rendering and JVM).
- **Disk**: 50 GB+ SSD storage (dedicated partition for `/app/uploads` and PostgreSQL database).
- **Software**: Docker Engine 24.0+ and Docker Compose v2.20+.

---

## 2. Reverse Proxy & SSL / TLS Termination

In production, run PrintMate behind **Nginx** or **Caddy** to provide HTTPS encryption on port 443, enforce rate limiting, and buffer large PDF file uploads.

### Sample Nginx Configuration (`/etc/nginx/sites-available/printmate.conf`):
```nginx
server {
    listen 80;
    server_name printmate.yourdomain.com;
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl http2;
    server_name printmate.yourdomain.com;

    ssl_certificate /etc/letsencrypt/live/printmate.yourdomain.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/printmate.yourdomain.com/privkey.pem;

    client_max_body_size 50M;

    # Application Web & API traffic
    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # Restrict actuator to internal network / VPN only
    location /actuator/ {
        allow 10.0.0.0/8;
        allow 192.168.1.0/24;
        deny all;
        proxy_pass http://127.0.0.1:8081/actuator/;
    }
}
```

---

## 3. Production Environment Configuration

Create a dedicated `.env` file on the deployment server:

```env
# Production Spring Profile
SPRING_PROFILES_ACTIVE=prod

# Application Ports
APP_PORT=8080
MANAGEMENT_PORT=8081

# PostgreSQL Credentials
POSTGRES_DB=printmate_prod
POSTGRES_USER=printmate_admin
POSTGRES_PASSWORD=ReplaceWithStrongSecret128!
POSTGRES_PORT=5432

# Storage Configuration
STORAGE_LOCATION=/app/uploads

# Admin Default Seed Credentials
ADMIN_EMAIL=admin@printmate.com
ADMIN_PASSWORD=SuperAdminStrongPass987#
OPERATOR_EMAIL=operator@printmate.com
OPERATOR_PASSWORD=SuperOperatorPass654#

# Grafana Admin Password
GF_SECURITY_ADMIN_PASSWORD=GrafanaSecretPass321#
```

---

## 4. Deployment Execution

```bash
# Pull the latest verified image from GitHub Container Registry
docker pull ghcr.io/<your-github-username>/printmate:latest

# Start application and databases as background daemons
docker compose -f docker-compose.yml up -d

# Verify all containers are healthy
docker compose ps
```

---

## 5. Backup & Disaster Recovery

### Automated Database Backup (Daily Cron Job)
```bash
#!/bin/bash
BACKUP_DIR="/var/backups/printmate"
mkdir -p $BACKUP_DIR
TIMESTAMP=$(date +"%Y%m%d_%H%M%S")

# Dump PostgreSQL database
docker exec -t printmate-postgres pg_dump -U printmate_admin printmate_prod > "$BACKUP_DIR/db_$TIMESTAMP.sql"

# Archive uploaded PDF documents
tar -czf "$BACKUP_DIR/uploads_$TIMESTAMP.tar.gz" -C /var/lib/docker/volumes/printmate_app-uploads/_data .

# Keep only last 14 days of backups
find $BACKUP_DIR -type f -mtime +14 -delete
```

### Database Restore Procedure
```bash
# Restore PostgreSQL dump
cat /var/backups/printmate/db_20261114.sql | docker exec -i printmate-postgres psql -U printmate_admin -d printmate_prod
```

