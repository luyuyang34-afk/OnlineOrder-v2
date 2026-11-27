#!/usr/bin/env bash
# Creates/updates the "QuickBite" CloudWatch dashboard for the ECS Express service.
# Usage: ALB_NAME=app/xxx/yyy LOG_GROUP=/aws/ecs/default/onlineorder-6662 ./infra/create-dashboard.sh
# ALB_NAME is the part of the load balancer ARN after "loadbalancer/".
set -euo pipefail
REGION="${AWS_REGION:-us-east-2}"
: "${ALB_NAME:?set ALB_NAME}" "${LOG_GROUP:?set LOG_GROUP}"
body=$(sed -e "s|__REGION__|$REGION|g" -e "s|__ALB__|$ALB_NAME|g" -e "s|__LOG_GROUP__|$LOG_GROUP|g" \
  "$(dirname "$0")/cloudwatch-dashboard.json")
aws cloudwatch put-dashboard --region "$REGION" --dashboard-name QuickBite --dashboard-body "$body"
