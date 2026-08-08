# S5 Spring Boot 最小服务端说明

## 目标

基于已建好的数据库表，提供支撑 MVP 的最小服务端能力。

## 数据库

已存在表结构，请直接以 `docs/ddl.sql` 为准。

```env
DB_URL=jdbc:mysql://127.0.0.1:3306/ai_pet?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai
DB_USERNAME=root
DB_PASSWORD=
```

## 核心表

- `user`
- `pet`
- `pet_state`
- `event_definition`
- `pet_event_record`
- `pet_memory`
- `pet_inventory`
- `npc_relation`
- `pet_diary`

## 最小接口范围

- 用户注册或设备登录
- 领养猫或狗
- 查询宠物状态
- 获取当天事件
- 提交选择
- 推进状态
- 写入记忆
- 写入日记
- 查询 7 天游玩进度

## 不做事项

- 不新增业务表
- 不拆微服务
- 不做管理后台
- 不做消息队列
- 不做复杂权限
- 不做额外内容系统

## 验收重点

- 能连上现有数据库
- 能读写宠物相关数据
- 事件实例具备幂等性
- 每日状态能正确推进
- 日记和记忆能落库

