#!/usr/bin/env bash
# Crea o actualiza el rol con el que CloudFormation despliega los stacks de SIMAP.
# Se ejecuta una vez por cuenta. Hace falta porque CloudFormation no puede
# reutilizar la sesión de `aws login` ("The security token ... is invalid").
#
# Uso: ./infra/aws/crear-rol-cloudformation.sh   (usa el perfil simap)
set -euo pipefail

export AWS_PROFILE="${AWS_PROFILE:-simap}" AWS_PAGER=""
ROL=simap-cloudformation
CUENTA=$(aws sts get-caller-identity --query Account --output text)

# Quién puede usar el rol: solo CloudFormation y solo desde esta cuenta.
CONFIANZA=$(cat <<JSON
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Principal": { "Service": "cloudformation.amazonaws.com" },
    "Action": "sts:AssumeRole",
    "Condition": { "StringEquals": { "aws:SourceAccount": "$CUENTA" } }
  }]
}
JSON
)

# Qué puede hacer: configurar buckets y roles llamados simap-archivos-*.
# No puede leer archivos, borrar buckets ni modificarse a sí mismo.
PERMISOS=$(cat <<JSON
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "Buckets",
      "Effect": "Allow",
      "Action": [
        "s3:CreateBucket", "s3:ListBucket", "s3:GetBucket*", "s3:PutBucket*",
        "s3:DeleteBucketPolicy", "s3:Get*Configuration",
        "s3:PutEncryptionConfiguration", "s3:PutLifecycleConfiguration",
        "s3:ListTagsForResource", "s3:TagResource", "s3:UntagResource"
      ],
      "Resource": "arn:aws:s3:::simap-archivos-*"
    },
    {
      "Sid": "RolDeLaEc2",
      "Effect": "Allow",
      "Action": [
        "iam:CreateRole", "iam:DeleteRole", "iam:GetRole", "iam:UpdateRole",
        "iam:UpdateRoleDescription", "iam:UpdateAssumeRolePolicy", "iam:PassRole",
        "iam:PutRolePolicy", "iam:DeleteRolePolicy", "iam:GetRolePolicy",
        "iam:ListRolePolicies", "iam:ListAttachedRolePolicies",
        "iam:TagRole", "iam:UntagRole", "iam:ListInstanceProfilesForRole",
        "iam:CreateInstanceProfile", "iam:DeleteInstanceProfile", "iam:GetInstanceProfile",
        "iam:AddRoleToInstanceProfile", "iam:RemoveRoleFromInstanceProfile"
      ],
      "Resource": [
        "arn:aws:iam::$CUENTA:role/simap-archivos-*",
        "arn:aws:iam::$CUENTA:instance-profile/simap-archivos-*"
      ]
    }
  ]
}
JSON
)

if aws iam get-role --role-name "$ROL" >/dev/null 2>&1; then
  aws iam update-assume-role-policy --role-name "$ROL" --policy-document "$CONFIANZA"
else
  aws iam create-role --role-name "$ROL" --assume-role-policy-document "$CONFIANZA" \
    --description "CloudFormation despliega los stacks de SIMAP" \
    --tags Key=proyecto,Value=simap >/dev/null
fi
aws iam put-role-policy --role-name "$ROL" --policy-name despliegue --policy-document "$PERMISOS"

aws iam get-role --role-name "$ROL" --query Role.Arn --output text
