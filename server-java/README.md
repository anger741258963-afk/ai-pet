# Virtual AI Pet Server

Spring Boot 单体服务，直接使用 `../docs/ddl.sql` 中已有的 MySQL 表。

## 启动

```bash
DB_URL='jdbc:mysql://127.0.0.1:3306/ai_pet?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai' \
DB_USERNAME=root \
DB_PASSWORD='' \
mvn spring-boot:run
```

服务默认监听 `http://127.0.0.1:8080`，健康检查地址为 `/api/health`。

## Production Profile

生产启动必须显式使用 `production` Profile，并通过环境变量提供至少 32 字符的认证密钥：

```bash
SPRING_PROFILES_ACTIVE=production \
VIRTUAL_PET_AUTH_SECRET='由发布环境注入的随机密钥' \
DB_URL='jdbc:mysql://db-host:3306/ai_pet?...' \
DB_USERNAME='app-user' \
DB_PASSWORD='由发布环境注入' \
java -jar target/virtual-ai-pet-server-0.1.0.jar
```

Production Profile 会拒绝开发认证、DevClock、运行时通知/分析 schema bootstrap、详细框架错误、模拟推送投递和通配 CORS。真实凭据不得写入脚本或仓库。
