#!/bin/bash
set -e

if ! command -v ufw >/dev/null 2>&1; then
        sudo apt-get update -y
        sudo apt-get install -y ufw
fi

sudo ufw --force reset
sudo ufw default deny incoming
sudo ufw default allow outgoing
sudo ufw allow in on lo
sudo ufw allow out on lo
#sudo ufw allow OpenSSH

# Allow clients->proxy HTTPS (clients are on 192.168.4.0/24 via enp0s8).
sudo ufw allow in on enp0s8 from 192.168.4.0/24 to any port 8081 proto tcp

sudo ufw --force enable
sudo ufw reload
sudo systemctl enable NetworkManager
sudo systemctl restart NetworkManager

sudo ifconfig enp0s9 192.168.3.1/24 up
sudo ifconfig enp0s8 192.168.4.1/24 up



sudo tee -a /etc/network/interfaces > /dev/null <<'EOF'
source /etc/network/interfaces.d/*

auto lo enp0s8 enp0s9
iface lo inet loopback

iface enp0s8 inet static
        address 192.168.4.1
        netmask 255.255.255.0

iface enp0s9 inet static
        address 192.168.3.1
        netmask 255.255.255.0
        gateway 192.168.3.2
EOF
