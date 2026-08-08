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
