# Put RideNow on an AWS EC2 Server

**Yes, RideNow can run on one EC2 server with Docker Compose.** This is a reasonable way to make a demo or learning
version available on the internet. For a real ride service with customers, one server is not enough for reliable
operation: the app, database, and Redis would all stop if that server failed.

This guide uses Ubuntu on EC2. AWS's security group acts like a firewall around the server. We will let website visitors
use port 80, and let you connect to the server on port 22 only from your own IP address. Add port 443 after you set up
HTTPS. We will not open the API, MySQL, or Redis ports to the
internet. [AWS explains security groups and inbound rules here](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/creating-security-group.html).

## Before you start

You need:

- An AWS account. EC2, storage, data transfer, and other services may cost money. Check current prices for your AWS
  region before launching the server.
- The RideNow project files, available from a Git repository or on your computer.
- A domain name if you want a name such as `ridenow.example.com`. A domain is optional for an IP-based demo.

For a small demo, choose a Linux EC2 instance with at least 2 vCPUs and 4 GB of memory, and give it at least 30 GB of
disk space. This is a starting point, not a promise of performance; monitor the server and increase its size if it runs
low on memory or disk.

## Step 1: Create the EC2 server

1. Open the [EC2 console](https://console.aws.amazon.com/ec2/) and choose **Launch instance**.
2. Give it a name, such as `ridenow-demo`.
3. Choose a current Ubuntu Server LTS image.
4. Choose an instance size with at least 2 vCPUs and 4 GB memory for a demo.
5. Create or choose a key pair. Download and keep the private key file somewhere safe. AWS cannot give you the private
   key again.
6. Create a security group with these inbound rules:

   | Type | Port | Source |
         | --- | ---: | --- |
   | SSH | `22` | **My IP** |
   | HTTP | `80` | Anywhere, so visitors can open the demo |
   | HTTPS | `443` | Add this later, when HTTPS is set up |

   Do not add rules for ports `3000`, `8082`, `8083`, `3306`, `3308`, or `6379`. Visitors should enter through the
   website, not connect directly to the API or databases. AWS recommends limiting SSH access to your own IP or
   network. [See AWS security group examples](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/security-group-rules-reference.html).

7. Set the disk size to at least 30 GB, then launch the instance.
8. Wait until the instance status checks pass. Copy its public IPv4 address.

## Step 2: Connect to the server

From PowerShell on Windows, use the path to your downloaded key and the server's public IP:

```powershell
ssh -i "C:\path\to\your-key.pem" ubuntu@YOUR_EC2_PUBLIC_IP
```

Replace the key path and `YOUR_EC2_PUBLIC_IP` with your values. For an Ubuntu server, the login name is usually
`ubuntu`. AWS has more connection options and troubleshooting steps in
its [Linux connection guide](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/connect-to-linux-instance.html).

## Step 3: Install Docker

Run these commands after you connect to the server. They install Docker Engine and the Compose plugin from Docker's
official Ubuntu package repository. The commands
follow [Docker's Ubuntu installation guide](https://docs.docker.com/engine/install/ubuntu/).

```bash
sudo apt update
sudo apt install -y ca-certificates curl git
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
sudo tee /etc/apt/sources.list.d/docker.sources > /dev/null <<EOF
Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}")
Components: stable
Architectures: $(dpkg --print-architecture)
Signed-By: /etc/apt/keyrings/docker.asc
EOF
sudo apt update
sudo apt install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo docker run hello-world
```

Use `sudo` before Docker commands on this server. This avoids changing Docker access for your Linux user.

## Step 4: Copy RideNow to the server

### If the project is in a Git repository

Use the repository's clone address instead of the example text below:

```bash
git clone YOUR_REPOSITORY_ADDRESS ridenow
cd ridenow
```

For a private repository, set up a safe way for the server to access it. Do not put a private access token in a command
that may be saved in terminal history.

### If the project is only on your computer

Use a file transfer program such as WinSCP to copy the project folder to `/home/ubuntu/ridenow`. Do not copy your local
`.env` file, database files, or `target` folder. Create a new `.env` on the server in the next step.

Then connect to EC2 and enter the project folder:

```bash
cd ~/ridenow
```

You should see `docker-compose.yaml` in that folder. Check with:

```bash
ls
```

## Step 5: Set server passwords and ports

Create a server-only settings file:

```bash
cp .env.example .env
nano .env
```

Change these values in `.env` to strong, unique values:

- `MYSQL_ROOT_PASSWORD`
- `MYSQL_PASSWORD`
- `JWT_SECRET`
- `ADMIN_BOOTSTRAP_PASSWORD` if you want a first admin login

You can make random passwords/secrets with `openssl rand -base64 36`. Use a different value for each setting. For the
JWT secret, paste the full generated value. Do not share `.env` or commit it to Git.

Also change the website port so visitors use normal web port 80:

```text
FRONTEND_PUBLISHED_PORT=80
```

The API, MySQL, and Redis can keep their default host ports because the EC2 security group will not allow internet
traffic to them. Only the website needs to be reachable publicly.

In `nano`, save with `Ctrl+O`, press `Enter`, then exit with `Ctrl+X`.

## Step 6: Start RideNow

From the project folder on EC2, build and start the app in the background:

```bash
sudo docker compose up --build -d
```

Check that the services are running:

```bash
sudo docker compose ps
sudo docker compose logs --tail=100
```

The API applies database changes when it starts. Check the API from the server:

```bash
curl http://localhost:8083/actuator/health
```

You should see a response containing `"status":"UP"`. Open this address in your browser, replacing the example IP:

```text
http://YOUR_EC2_PUBLIC_IP
```

The site is served on port 80, and its Nginx service sends API and WebSocket traffic to the backend. You do not need to
open ports 3000 or 8083 for visitors.

## Step 7: Keep the server address stable (optional)

An EC2 public IP can change when an instance is stopped and started. If you want a fixed address, allocate and attach an
Elastic IP. AWS may charge for public IPv4 addresses; check the current price before allocating one.

If you have a domain, add a DNS `A` record that points to the server's fixed public IP. Then set up HTTPS before sharing
the app broadly. The current Compose setup serves HTTP; it does not automatically create HTTPS certificates. A common
next step is a host reverse proxy or AWS load balancer with a certificate. HTTPS is also needed for browser location
access on a public site.

## Updating RideNow later

If the project is in Git, connect to EC2 and run:

```bash
cd ~/ridenow
git pull
sudo docker compose up --build -d
sudo docker compose ps
```

Back up important database data before updates. Do not run `sudo docker compose down -v` unless you intend to delete the
database and Redis data.

## Important limits

This one-server setup is for a demo or learning. The website, API, MySQL, and Redis all share one machine. If that
machine stops, the whole app stops. EC2 disk volumes are not a database backup. Set up backups and HTTPS before relying
on the data.

Before real customers use RideNow, plan for HTTPS, automatic database backups, monitoring, protected secrets, and a
recovery plan. A more reliable AWS design would typically put the database in Amazon RDS, use managed Redis, and run the
app behind an HTTPS load balancer. The current app also does not include real road routing, payments, or a production
map service.
