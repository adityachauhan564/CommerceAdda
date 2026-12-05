variable "aws_region" {
  type        = string
  description = "Primary AWS region for CommerceAdda deployment."
  default     = "ap-south-1"
}

variable "environment" {
  type        = string
  description = "Deployment environment label (e.g. staging, prod)."
  default     = "prod"
}

variable "project_name" {
  type        = string
  description = "Resource naming prefix."
  default     = "commerceadda"
}

variable "vpc_cidr" {
  type        = string
  description = "CIDR block for the CommerceAdda VPC."
  default     = "10.20.0.0/16"
}

variable "availability_zones" {
  type        = list(string)
  description = "Two Availability Zones for multi-AZ ALB, ECS, RDS, Redis, and MSK."
  default     = ["ap-south-1a", "ap-south-1b"]
}

variable "github_org" {
  type        = string
  description = "GitHub organization or owner allowed to assume the OIDC deploy role."
  default     = "adityachauhan564"
}

variable "github_repo" {
  type        = string
  description = "GitHub repository name allowed to assume the OIDC deploy role."
  default     = "CommerceAdda"
}

variable "domain_name" {
  type        = string
  description = "Root custom domain (e.g. commerceadda.example.com). Leave empty until Route 53 DNS is attached."
  default     = ""
}

variable "route53_zone_id" {
  type        = string
  description = "Existing Route 53 hosted zone ID for DNS + ACM validation records."
  default     = ""
}

variable "enable_https" {
  type        = bool
  description = "Enable HTTPS 443 ALB listener + HTTP->HTTPS redirect (requires valid domain_name and route53_zone_id)."
  default     = false
}

variable "rds_instance_class" {
  type        = string
  description = "RDS PostgreSQL 16 instance class."
  default     = "db.t4g.medium"
}

variable "rds_allocated_storage" {
  type        = number
  description = "Initial RDS storage in GiB."
  default     = 50
}

variable "rds_multi_az" {
  type        = bool
  description = "Enable Multi-AZ standby for PostgreSQL."
  default     = true
}

variable "rds_master_username" {
  type        = string
  description = "Master username for RDS PostgreSQL."
  default     = "commerceadda"
}

variable "rds_master_password" {
  type        = string
  description = "Initial RDS master password stored into AWS Secrets Manager."
  sensitive   = true
  default     = "change-via-tfvars-before-apply"
}

variable "jwt_signing_secret" {
  type        = string
  description = "HS256/HS512 signing secret (>=32 bytes) shared via Secrets Manager."
  sensitive   = true
  default     = "change-via-tfvars-min-32-bytes-long"
}

variable "payment_webhook_secret" {
  type        = string
  description = "HMAC webhook verification secret stored in Secrets Manager."
  sensitive   = true
  default     = "change-webhook-secret-via-tfvars"
}

variable "elasticache_node_type" {
  type        = string
  description = "ElastiCache Redis node type."
  default     = "cache.t4g.small"
}

variable "elasticache_num_nodes" {
  type        = number
  description = "Number of Redis nodes (2 enables automatic failover across AZs)."
  default     = 2
}

variable "msk_instance_type" {
  type        = string
  description = "Amazon MSK Kafka broker instance type."
  default     = "kafka.t3.small"
}

variable "msk_ebs_volume_size" {
  type        = number
  description = "Per-broker EBS storage size in GiB."
  default     = 50
}

variable "log_retention_days" {
  type        = number
  description = "CloudWatch log retention in days."
  default     = 30
}

variable "image_tag" {
  type        = string
  description = "Container image tag deployed to ECS Fargate tasks."
  default     = "latest"
}
