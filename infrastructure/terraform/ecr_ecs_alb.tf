locals {
  services = {
    "api-gateway" = {
      port    = 8080
      cpu     = 512
      memory  = 1024
      desired = 2
      db      = ""
    }
    "identity-service" = {
      port    = 8081
      cpu     = 512
      memory  = 1024
      desired = 2
      db      = "identity_db"
    }
    "catalog-service" = {
      port    = 8082
      cpu     = 512
      memory  = 1024
      desired = 2
      db      = "catalog_db"
    }
    "cart-service" = {
      port    = 8083
      cpu     = 512
      memory  = 1024
      desired = 1
      db      = "cart_db"
    }
    "inventory-service" = {
      port    = 8084
      cpu     = 512
      memory  = 1024
      desired = 2
      db      = "inventory_db"
    }
    "order-service" = {
      port    = 8085
      cpu     = 512
      memory  = 1024
      desired = 2
      db      = "order_db"
    }
    "payment-service" = {
      port    = 8086
      cpu     = 512
      memory  = 1024
      desired = 2
      db      = "payment_db"
    }
    "notification-service" = {
      port    = 8087
      cpu     = 256
      memory  = 512
      desired = 1
      db      = "notification_db"
    }
  }
}

resource "aws_ecr_repository" "services" {
  for_each             = local.services
  name                 = "${local.name_prefix}/${each.key}"
  image_tag_mutability = "MUTABLE"

  image_scanning_configuration {
    scan_on_push = true
  }
}

resource "aws_ecr_lifecycle_policy" "services" {
  for_each   = aws_ecr_repository.services
  repository = each.value.name

  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "Keep last 10 images per service"
      selection = {
        tagStatus   = "any"
        countType   = "imageCountMoreThan"
        countNumber = 10
      }
      action = { type = "expire" }
    }]
  })
}

resource "aws_cloudwatch_log_group" "services" {
  for_each          = local.services
  name              = "/ecs/${local.name_prefix}/${each.key}"
  retention_in_days = var.log_retention_days
}

resource "aws_ecs_cluster" "main" {
  name = "${local.name_prefix}-cluster"

  setting {
    name  = "containerInsights"
    value = "enabled"
  }
}

resource "aws_service_discovery_private_dns_namespace" "internal" {
  name        = "${var.project_name}.local"
  description = "Private Cloud Map DNS namespace for internal CommerceAdda RPC"
  vpc         = aws_vpc.main.id
}

resource "aws_service_discovery_service" "services" {
  for_each = local.services
  name     = each.key

  dns_config {
    namespace_id = aws_service_discovery_private_dns_namespace.internal.id
    dns_records {
      ttl  = 10
      type = "A"
    }
    routing_policy = "MULTIVALUE"
  }

  health_check_custom_config {
    failure_threshold = 1
  }
}

# Application Load Balancer -> api-gateway
resource "aws_lb" "api" {
  name               = "${local.name_prefix}-alb"
  internal           = false
  load_balancer_type = "application"
  security_groups    = [aws_security_group.alb.id]
  subnets            = aws_subnet.public[*].id
}

resource "aws_lb_target_group" "api_gateway" {
  name        = "${local.name_prefix}-gw-tg"
  port        = 8080
  protocol    = "HTTP"
  vpc_id      = aws_vpc.main.id
  target_type = "ip"

  health_check {
    path                = "/actuator/health"
    interval            = 30
    timeout             = 5
    healthy_threshold   = 2
    unhealthy_threshold = 3
    matcher             = "200"
  }
}

resource "aws_lb_listener" "http" {
  load_balancer_arn = aws_lb.api.arn
  port              = 80
  protocol          = "HTTP"

  dynamic "default_action" {
    for_each = var.enable_https ? [1] : []
    content {
      type = "redirect"
      redirect {
        port        = "443"
        protocol    = "HTTPS"
        status_code = "HTTP_301"
      }
    }
  }

  dynamic "default_action" {
    for_each = var.enable_https ? [] : [1]
    content {
      type             = "forward"
      target_group_arn = aws_lb_target_group.api_gateway.arn
    }
  }
}

resource "aws_lb_listener" "https" {
  count             = var.enable_https && var.domain_name != "" ? 1 : 0
  load_balancer_arn = aws_lb.api.arn
  port              = 443
  protocol          = "HTTPS"
  ssl_policy        = "ELBSecurityPolicy-TLS13-1-2-2021-06"
  certificate_arn   = aws_acm_certificate_validation.main[0].certificate_arn

  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.api_gateway.arn
  }
}

resource "aws_ecs_task_definition" "services" {
  for_each                 = local.services
  family                   = "${local.name_prefix}-${each.key}"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = each.value.cpu
  memory                   = each.value.memory
  execution_role_arn       = aws_iam_role.ecs_task_execution.arn
  task_role_arn            = aws_iam_role.ecs_task.arn

  container_definitions = jsonencode([{
    name      = each.key
    image     = "${aws_ecr_repository.services[each.key].repository_url}:${var.image_tag}"
    essential = true
    portMappings = [{
      containerPort = each.value.port
      protocol      = "tcp"
    }]
    environment = [
      { name = "SERVER_PORT", value = tostring(each.value.port) },
      { name = "POSTGRES_HOST", value = aws_db_instance.postgres.address },
      { name = "POSTGRES_PORT", value = tostring(aws_db_instance.postgres.port) },
      { name = "POSTGRES_USER", value = var.rds_master_username },
      { name = "REDIS_HOST", value = aws_elasticache_replication_group.redis.primary_endpoint_address },
      { name = "REDIS_PORT", value = "6379" },
      { name = "CACHE_TYPE", value = each.key == "catalog-service" ? "redis" : "none" },
      { name = "KAFKA_BOOTSTRAP_SERVERS", value = aws_msk_cluster.kafka.bootstrap_brokers },
      { name = "KAFKA_ENABLED", value = "true" },
      { name = "IDENTITY_SERVICE_URL", value = "http://identity-service.${var.project_name}.local:8081" },
      { name = "CATALOG_SERVICE_URL", value = "http://catalog-service.${var.project_name}.local:8082" },
      { name = "CART_SERVICE_URL", value = "http://cart-service.${var.project_name}.local:8083" },
      { name = "INVENTORY_SERVICE_URL", value = "http://inventory-service.${var.project_name}.local:8084" },
      { name = "ORDER_SERVICE_URL", value = "http://order-service.${var.project_name}.local:8085" },
      { name = "PAYMENT_SERVICE_URL", value = "http://payment-service.${var.project_name}.local:8086" },
      { name = "NOTIFICATION_SERVICE_URL", value = "http://notification-service.${var.project_name}.local:8087" }
    ]
    secrets = [
      { name = "POSTGRES_PASSWORD", valueFrom = "${aws_secretsmanager_secret.app_secrets.arn}:POSTGRES_PASSWORD::" },
      { name = "JWT_SECRET", valueFrom = "${aws_secretsmanager_secret.app_secrets.arn}:JWT_SECRET::" },
      { name = "PAYMENT_WEBHOOK_SECRET", valueFrom = "${aws_secretsmanager_secret.app_secrets.arn}:PAYMENT_WEBHOOK_SECRET::" }
    ]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        "awslogs-group"         = aws_cloudwatch_log_group.services[each.key].name
        "awslogs-region"        = var.aws_region
        "awslogs-stream-prefix" = "ecs"
      }
    }
  }])
}

resource "aws_ecs_service" "services" {
  for_each        = local.services
  name            = each.key
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.services[each.key].arn
  desired_count   = each.value.desired
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = aws_subnet.app[*].id
    security_groups  = [aws_security_group.ecs_tasks.id]
    assign_public_ip = false
  }

  service_registries {
    registry_arn = aws_service_discovery_service.services[each.key].arn
  }

  dynamic "load_balancer" {
    for_each = each.key == "api-gateway" ? [1] : []
    content {
      target_group_arn = aws_lb_target_group.api_gateway.arn
      container_name   = "api-gateway"
      container_port   = 8080
    }
  }

  depends_on = [aws_lb_listener.http]
}
