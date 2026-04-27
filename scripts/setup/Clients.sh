#!/bin/bash
set -e

CLIENT_ID="$1"
BASE_IP=5
NETWORK="192.168.4"
GATEWAY="192.168.4.1"

if [[ -z "$CLIENT_ID" || ! "$CLIENT_ID" =~ ^[0-9]+$ ]]; then
    echo "Usage: $0 <client_number>"
    exit 1
fi

IP_LAST=$((BASE_IP + CLIENT_ID - 1))
CLIENT_IP="$NETWORK.$IP_LAST"

echo "[*] Configuring client $CLIENT_ID with IP $CLIENT_IP"
sudo systemctl enable NetworkManager
sudo systemctl restart NetworkManager

sudo ifconfig enp0s8 "$CLIENT_IP/24" up



sudo tee /etc/network/interfaces > /dev/null <<EOF
source /etc/network/interfaces.d/*

auto lo enp0s8
iface lo inet loopback

iface enp0s8 inet static
        address $CLIENT_IP
        netmask 255.255.255.0
        gateway $GATEWAY
EOF

echo "net.ipv4.conf.all.arp_ignore=2" | sudo tee -a /etc/sysctl.conf
echo "net.ipv4.conf.all.arp_announce=2" | sudo tee -a /etc/sysctl.conf

sudo ufw deny from 192.168.4.0/24
sudo ufw deny out to 192.168.4.0/24

sudo ufw allow out to 192.168.4.1
sudo ufw allow from 192.168.4.1

echo "[+] Done."
