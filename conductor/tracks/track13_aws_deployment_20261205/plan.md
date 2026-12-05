# Track 13 Plan: AWS Deployment Preparation (Phase 13)

- [x] Branch `feat/track-13-aws-deployment` from synced `main` and initialize Track 13 governance
- [x] **Phase 1 — Production Dockerfiles & `.dockerignore`:** Create multi-stage non-root Dockerfiles for all 8 backend microservices and `frontend/` (`nginx.conf` SPA routing + security headers) and test image builds cleanly
- [x] **Phase 2 — Modular AWS Terraform IaC (`infrastructure/terraform/`):** Author clean validated Terraform covering VPC, ECR, RDS, ElastiCache, MSK, ALB, ECS Fargate, S3+CloudFront, Secrets Manager, CloudWatch, Route 53, ACM, and GitHub OIDC IAM role
- [x] **Phase 3 — GitHub Actions OIDC Deployment Workflow:** Add `.github/workflows/deploy-aws.yml` with OIDC auth, matrix ECR build/push, S3+CloudFront frontend deploy, and ECS service rollouts
- [x] **Phase 4 — Runbooks, Cost Drivers & Validation Gate:** Author `docs/aws-deployment.md`, update `docs/README.md`, run `terraform fmt -check` + `terraform validate` (`hashicorp/terraform`), verify Dockerfile builds, verify `CommerceHub` zero-hit, and run backend/frontend test suites
