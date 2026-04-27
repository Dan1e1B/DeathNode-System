#!/bin/bash

set -euo pipefail

sudo apt-get update -y
sudo DEBIAN_FRONTEND=noninteractive apt-get upgrade -y

# Dependencies for running DeathNode on Ubuntu
sudo apt-get install -y \
	net-tools \
	ca-certificates \
	curl \
	git \
	openjdk-17-jdk \
	maven \
	jq \
	ufw

java -version
mvn -version

echo "nameserver 8.8.8.8" | sudo tee /etc/resolv.conf > /dev/null
