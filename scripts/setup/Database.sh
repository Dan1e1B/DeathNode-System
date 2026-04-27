#!/bin/bash
set -euo pipefail

# =========================
# CONFIG
# =========================
DB_NAME="projeto"
DB_USER="server"
DB_PASS="A23_projeto!"

IP_ADDR="192.168.2.3"
NETMASK="255.255.255.0"
GATEWAY="192.168.2.2"

IFACE="enp0s8"

# =========================
# FUNCTIONS
# =========================

setup_database() {
    echo "[+] Setting up PostgreSQL..."

    sudo apt-get update -y
    sudo apt-get install -y postgresql postgresql-contrib
    sudo systemctl enable --now postgresql

    PG_VERSION=$(ls /etc/postgresql | head -n 1)
    PG_HBA="/etc/postgresql/$PG_VERSION/main/pg_hba.conf"
    PG_CONF="/etc/postgresql/$PG_VERSION/main/postgresql.conf"

    sudo -i -u postgres psql <<EOF
ALTER DATABASE postgres REFRESH COLLATION VERSION;
ALTER DATABASE template1 REFRESH COLLATION VERSION;
EOF



        # create database if it does not exist
        if ! sudo -i -u postgres psql -tAc "SELECT 1 FROM pg_database WHERE datname='$DB_NAME'" | grep -q 1; then
        sudo -i -u postgres psql -c "CREATE DATABASE $DB_NAME;"
        fi

        # create role if it does not exist
        if ! sudo -i -u postgres psql -tAc "SELECT 1 FROM pg_roles WHERE rolname='$DB_USER'" | grep -q 1; then
        sudo -i -u postgres psql -c "CREATE ROLE $DB_USER LOGIN PASSWORD '$DB_PASS';"
        fi

        # grants
        sudo -i -u postgres psql -c "GRANT ALL PRIVILEGES ON DATABASE $DB_NAME TO $DB_USER;"
        sudo -i -u postgres psql -d "$DB_NAME" -c "GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO $DB_USER;"
        sudo -i -u postgres psql -d "$DB_NAME" -c "ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON TABLES TO $DB_USER;"

    sudo cp "$PG_HBA" "$PG_HBA.bak"

    sudo sed -i "s/^local\s\+all\s\+all\s\+peer/local all all scram-sha-256/" "$PG_HBA"
    echo "host    all     all     0.0.0.0/0   scram-sha-256" | sudo tee -a "$PG_HBA"

    sudo sed -i "s/^#listen_addresses = 'localhost'/listen_addresses = '*'/" "$PG_CONF"

    sudo systemctl restart postgresql

    echo "[✓] Database setup complete"
}

setup_network() {
    echo "[+] Configuring network..."

    if ! command -v ufw >/dev/null 2>&1; then
        sudo apt-get update -y
        sudo apt-get install -y ufw
    fi

    sudo ufw --force reset

    # Default: block inbound, allow outbound (keeps apt and replies working).
    sudo ufw default deny incoming
    sudo ufw default allow outgoing

    # Allow loopback
    sudo ufw allow in on lo
    sudo ufw allow out on lo

    # Keep SSH access
    #sudo ufw allow OpenSSH

    # Allow PostgreSQL from the Server network (192.168.2.0/24) into this DB host.
    sudo ufw allow in on "$IFACE" from 192.168.2.0/24 to any port 5432 proto tcp

    # Enable firewall
    sudo ufw --force enable
    sudo ufw reload

        echo "net.ipv4.conf.all.arp_ignore=2" | sudo tee -a /etc/sysctl.conf
        echo "net.ipv4.conf.all.arp_announce=2" | sudo tee -a /etc/sysctl.conf


    sudo systemctl enable NetworkManager
    sudo systemctl restart NetworkManager

    sudo ifconfig $IFACE $IP_ADDR/24 up



    sudo tee /etc/network/interfaces > /dev/null <<EOF
source /etc/network/interfaces.d/*


auto lo $IFACE
iface lo inet loopback

iface $IFACE inet static
        address $IP_ADDR
        netmask $NETMASK
        gateway $GATEWAY
EOF

    echo "[✓] Network setup complete"
}

setup_database
setup_network
