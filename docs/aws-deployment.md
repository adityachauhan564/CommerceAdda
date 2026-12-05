# CommerceAdda — AWS Deployment Runbook & Cost Drivers (`Phase 13`)

This runbook documents how to containerize, provision, deploy, monitor, and operate **CommerceAdda** on AWS using the Terraform IaC in [infrastructure/terraform/](../infrastructure/terraform/), multi-stage Dockerfiles (`services/*/Dockerfile`, [frontend/Dockerfile](../frontend/Dockerfile)), and passwordless GitHub Actions OIDC CI/CD ([deploy-aws.yml](../.github/workflows/deploy-aws.yml)).

---

## 1. Container & AWS Topology Summary

- **Frontend Delivery:** Static Vite SPA built in [frontend/Dockerfile](../frontend/Dockerfile) (or pushed directly to private S3 via CI), served behind **CloudFront (OAC TLS)** with `/index.html` SPA rewrite on 403/404 and `/api/*` forwarded directly to the **Application Load Balancer (ALB)**. An alternative self-contained Nginx container image (`frontend/nginx.conf`, non-root on port `8080`) is also provided for ECS or reverse-proxy hosting.
- **API Edge & Internal Service Discovery:** ALB routes internet traffic to **ECS Fargate `api-gateway`** (`8080`). Downstream calls use AWS **Cloud Map Private DNS** (`commerceadda.local`: `identity-service.commerceadda.local:8081` ... `notification-service.commerceadda.local:8087`) inside isolated private subnets.
- **Stateful Tiers (Private Data Subnets):**
  - **Amazon RDS PostgreSQL 16** hosting all 7 logical databases (`identity_db`, `catalog_db`, `cart_db`, `inventory_db`, `order_db`, `payment_db`, `notification_db`).
  - **Amazon ElastiCache Redis 7** powering Gateway token-bucket rate limiting and `catalog-service` cache-aside reads (`CACHE_TYPE=redis`).
  - **Amazon MSK (Kafka 3.6)** carrying domain/outbox/DLQ topics across services.
- **Security & Secrets:** Secrets (`POSTGRES_PASSWORD`, `JWT_SECRET`, `PAYMENT_WEBHOOK_SECRET`) are stored in **AWS Secrets Manager** and injected directly into ECS containers via the Task Execution IAM Role. GitHub Actions uses **AWS OIDC** (`aws_iam_openid_connect_provider`) with zero long-lived IAM keys.

---

## 2. First-Time Provisioning & Bootstrap Runbook

1. **Create Remote Terraform State Backend (one-time per AWS account):**
   - Create an encrypted versioned S3 bucket and DynamoDB lock table, then uncomment and configure the `backend "s3"` block in [versions.tf](../infrastructure/terraform/versions.tf).
2. **Prepare Secrets & Variables:**
   - Copy [terraform.tfvars.example](../infrastructure/terraform/terraform.tfvars.example) to an untracked `terraform.tfvars` (ignored by Git) or export `TF_VAR_rds_master_password`, `TF_VAR_jwt_signing_secret`, and `TF_VAR_payment_webhook_secret`.
3. **Provision Infrastructure (with explicit operator review):**
   ```bash
   cd infrastructure/terraform
   terraform init
   terraform plan -out=tfplan
   terraform apply tfplan
   ```
4. **Initialize Logical PostgreSQL Databases:**
   - From a bastion / ECS one-off task inside the VPC, execute [scripts/init-databases.sql](../scripts/init-databases.sql) against the RDS writer endpoint so all 7 logical DBs exist before application Flyway migrations run.
5. **Configure GitHub Repository Variables (no static IAM keys needed):**
   - `AWS_DEPLOY_ROLE_ARN` -> Terraform output `github_oidc_deploy_role_arn`
   - `AWS_REGION` -> e.g. `ap-south-1`
   - `ECS_CLUSTER_NAME` -> Terraform output `ecs_cluster_name`
   - `FRONTEND_S3_BUCKET` -> Terraform output `frontend_s3_bucket`
   - `CLOUDFRONT_DISTRIBUTION_ID` -> Terraform output `cloudfront_distribution_id`
   - Optional custom DNS: set `domain_name`, `route53_zone_id`, and `enable_https = true` in `terraform.tfvars` to wire Route 53 Alias records + regional ALB ACM cert + `us-east-1` CloudFront ACM cert.

---

## 3. Rollout, Flyway Migrations & Rollback Runbook

- **Database Schema Safety:** All backend services run **Flyway** automatically on startup in forward-compatible `ddl-auto: validate` mode. Schema changes must remain backwards-compatible across rolling task updates (expand/contract).
- **ECS Rolling Update & Health Verification:** Every Dockerfile includes a container `HEALTHCHECK` against `/actuator/health` (Java services) or `/healthz` (Frontend Nginx), paired with ALB health checks on `api-gateway`.
- **Service Rollback:**
  1. Trigger `Deploy to AWS (OIDC)` against the prior Git tag/SHA or revert task definition revision in ECS:
     ```bash
     aws ecs update-service --cluster commerceadda-prod-cluster --service <svc> --task-definition <family>:<previous-revision>
     ```
  2. For frontend regressions, sync prior build artifacts to S3 and run `aws cloudfront create-invalidation --distribution-id <ID> --paths "/*"`.
- **Log Inspection:** All containers stream structured logs (`[%X{traceId},%X{spanId},%X{correlationId}]`) to CloudWatch Log Groups `/ecs/commerceadda-<env>/<service>` (`log_retention_days = 30`).

---

## 4. Monthly AWS Cost Drivers & Right-Sizing Trade-offs

Exact monthly spend depends on AWS region (`ap-south-1` vs `us-east-1`), traffic volume, and Savings Plans; the primary **cost drivers** are:

| Infrastructure Tier | Production Defaults (`terraform.tfvars`) | Cost Driver Mechanics | Cost-Optimized Portfolio / Staging Option |
| :--- | :--- | :--- | :--- |
| **Compute (ECS Fargate)** | 14 tasks across 8 services (0.5 vCPU / 1 GB each; `notification`: 0.25/0.5 GB) | Priced per vCPU-hour and GB-memory-hour (`~14` continuously running tasks). | Drop `desired_count` to `1` per service (`~8` tasks) or use Fargate Spot for stateless test workloads. |
| **Managed Postgres (RDS)** | `db.t4g.medium`, `multi_az = true`, 50 GB `gp3` | **Multi-AZ doubles RDS instance + storage I/O cost** for automatic synchronous standby failover. | Set `rds_multi_az = false` and `db.t4g.micro` in non-prod. |
| **Managed Kafka (Amazon MSK)** | 2x `kafka.t3.small` + 50 GB EBS per broker | Provisioned brokers run 24/7 (always-on baseline even at low traffic). | In portfolio/dev environments, switch to MSK Serverless or single-node self-managed EC2/compose outside prod. |
| **ElastiCache Redis 7** | 2x `cache.t4g.small` (`num_cache_clusters = 2`) | Multi-node replication group bills per node-hour across 2 AZs. | Set `elasticache_num_nodes = 1` (`cache.t4g.micro`) for non-HA staging. |
| **Networking (NAT Gateway & ALB)** | 1 NAT Gateway + 1 Public ALB | NAT Gateway incurs fixed hourly charge + per-GB data processing; ALB charges hourly + LCU. | Keep 1 NAT Gateway for staging/cost savings (add 2nd NAT in prod only when strict per-AZ egress resilience is needed). |
| **CloudFront, S3, ECR, CloudWatch, Secrets Manager** | S3 private bucket + OAC + 8 ECR repos + 1 Secrets Manager secret + 30d logs | Usage-based (minimal baseline unless high egress TB/month or noisy debug logging). | Keep ECR lifecycle policies (`max 10 images`) and `log_retention_days` bounded (`14–30d`). |
