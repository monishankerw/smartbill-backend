#!/bin/bash
# Creates one database and one least-privilege user per SmartBill service.
# Runs once, on the first start of an empty MySQL data volume (docker-entrypoint-initdb.d).
# Passwords come only from environment variables (<SERVICE>_DB_PASSWORD); nothing is hardcoded.
set -euo pipefail

SERVICES="auth tenant user product inventory billing customer supplier purchase payment expense report subscription notification audit"

sql=""
for service in $SERVICES; do
  upper="$(printf '%s' "$service" | tr '[:lower:]' '[:upper:]')"
  password_var="${upper}_DB_PASSWORD"
  password="${!password_var:-}"
  if [ -z "$password" ]; then
    echo "ERROR: ${password_var} is not set; refusing to create smartbill_${service} without a password" >&2
    exit 1
  fi
  case "$password" in
    *"'"* | *'\'* | *'`'*)
      echo "ERROR: ${password_var} must not contain quotes, backticks or backslashes" >&2
      exit 1
      ;;
  esac
  database="smartbill_${service}"
  user="smartbill_${service}"
  sql+="CREATE DATABASE IF NOT EXISTS \`${database}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '${user}'@'%' IDENTIFIED BY '${password}';
ALTER USER '${user}'@'%' IDENTIFIED BY '${password}';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES, CREATE VIEW, SHOW VIEW, LOCK TABLES ON \`${database}\`.* TO '${user}'@'%';
"
  echo "Prepared database ${database} for user ${user}"
done
sql+="FLUSH PRIVILEGES;"

# MYSQL_PWD keeps the root password off the process list.
printf '%s\n' "$sql" | MYSQL_PWD="${MYSQL_ROOT_PASSWORD}" mysql --protocol=socket -uroot
echo "Created $(printf '%s\n' $SERVICES | wc -l | tr -d ' ') SmartBill service databases"
