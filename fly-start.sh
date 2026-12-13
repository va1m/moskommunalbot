#!/bin/sh
set -eu
: "${TELEGRAM_BOT_TOKEN:?Configure TELEGRAM_BOT_TOKEN in Fly Secrets}"
test -d /data
db=/data/moskommunalbot.sqlite
if [ ! -e "$db" ]; then
  tmp=$(mktemp /data/.moskommunalbot.XXXXXX)
  trap 'rm -f "$tmp"' EXIT
  sqlite3 -bail "$tmp" < /app/create-tables.sql
  mv "$tmp" "$db"
  trap - EXIT
fi
exec java -XX:+ExitOnOutOfMemoryError -Xmx96m "-Ddburl=jdbc:sqlite:$db" -jar /app/bot.jar
