# VirtualAIPet 开发 SOP

**版本：** v1.0  
**开发模式：** 个人开发 + ChatGPT + Codex  
**客户端：** Unity  
**服务端：** Java Spring Boot  
**目标：** 用最低成本完成 7 天体验验证，并验证真实付费意愿

## 一、项目总原则

### 1. 开发约束

项目当前只能依赖：

- 开发者本人
- ChatGPT
- Codex
- 免费且明确允许商业使用的模型和素材
- 第三方大模型 API

不得依赖：

- 外包
- 美术师
- 动画师
- 额外程序员
- 付费定制模型
- 持续人工写剧情
- 大量人工运营

### 2. 产品约束

第一版只做：

- 一只猫或狗
- 用户二选一领养
- 用户自定义名字
- 4 个地点
- 7 天连续故事
- 每天 1 个核心事件
- 每天 1 篇日记
- 首页直接陪伴聊天
- 每天最多约 30 条测试期聊天回应
- 1 到 2 个 NPC
- 20 到 30 个结构化事件
- 第 7 天成长回顾
- 19.9 元后续章节付费验证

### 3. 强制禁止事项

在验证成功前，不做：

- 多宠物
- 宠物繁殖
- 社区
- 好友
- 交易
- 装修系统
- 复杂小游戏
- 语音
- 实时开放世界
- 无限聊天
- 复杂动画
- 面部口型
- 高精度建模
- 微服务
- MQ
- Kubernetes
- 向量数据库
- 内容管理后台

## 二、整体开发阶段

```text
S0 项目初始化
→ S1 免费资源筛选
→ S2 Unity 模型冒烟
→ S3 第 1 天本地原型
→ S4 7 天本地规则版
→ S5 Spring Boot 最小服务端
→ S6 Unity 与服务端联调
→ S7 AI 表达接入
→ S7.1 首页直聊与记忆连接
→ S8 7 天完整体验
→ S9 埋点与测试发布
→ S10 真实付费验证
→ S11 决定继续或停止
```

## S0：项目初始化

### 目标

建立稳定的项目结构、代码仓库和文档目录。

### 操作步骤

1. 创建根目录

```text
VirtualAIPet/
├── client-unity/
├── server-java/
├── event-config/
├── docs/
├── tools/
└── third-party-licenses/
```

2. 创建 Git 仓库

```bash
git init
git branch -M main
```

创建开发分支：

```bash
git checkout -b develop
```

3. 创建基础文档

```text
docs/
├── README.md
├── PRODUCT_SCOPE.md
├── DEVELOPMENT_SOP.md
├── DECISIONS.md
└── CHANGELOG.md
```

4. 写入项目硬性范围

在 `PRODUCT_SCOPE.md` 中明确 MVP 只验证三件事：

1. 用户是否关心宠物离线生活
2. 用户是否会连续回来
3. 用户是否愿意支付 19.9 元继续体验

### 产出物

- Git 仓库
- 基础目录
- 项目范围文档
- 开发 SOP
- 决策记录文件

### 通过标准

- 项目可以提交到 Git
- 客户端、服务端、配置和文档目录已分开
- MVP 范围已经写死
- 不存在边开发边随意扩需求的情况

## 后续阶段说明

后续阶段将继续补充：

- 免费资源筛选与许可归档
- Unity 技术冒烟
- 第 1 天可点击原型
- 7 天规则版
- 最小服务端
- 联调
- AI 表达接入
- 埋点与测试发布
- 真实付费验证

## S2：Unity 模型技术冒烟

### 目标

验证猫狗模型是否真的可以在 Unity 中稳定运行。

### 操作步骤

#### 1. 创建 Unity 项目

建议：

```text
项目名：VirtualAIPet
模板：3D URP
方向：竖屏
首个目标：macOS Editor
第二目标：iOS
```

#### 2. 导入第三方资源

原始资源放在：

```text
Assets/ThirdParty/
```

业务代码放在：

```text
Assets/Game/
```

不得直接修改 `ThirdParty` 原文件。

#### 3. 创建统一动作枚举

```csharp
public enum PetAction
{
    Idle,
    Walk,
    Run,
    Sleep,
    Sit,
    Observe,
    Happy,
    Sad
}
```

#### 4. 建立动作降级规则

```text
Run     → Walk 加速
Sleep   → Sit
Sit     → Idle
Observe → Idle
Happy   → Idle + 简单粒子
Sad     → Sit 或 Idle
```

#### 5. 创建冒烟场景

场景只包含：

- 地面
- 摄像机
- 猫
- 狗
- 切换按钮
- 动作按钮
- 当前动作文字

#### 6. 测试内容

逐项测试：

- 猫 Idle
- 猫 Walk
- 猫 Sleep 或降级
- 狗 Idle
- 狗 Walk
- 狗 Sleep 或降级
- 猫狗切换
- 两点之间移动
- 转向
- 真机构建

### 产出物

```text
Assets/Game/Scenes/PetSmokeTest.unity
Docs/P0_FREE_PET_ASSET_SMOKE_TEST.md
```

### 通过标准

- 猫狗都能显示
- 无粉色材质
- 无明显骨骼变形
- Idle 和 Walk 正常
- 同一套业务代码控制猫狗
- 缺失动作可以降级
- 不需要 Blender
- 能完成 iOS Build

### 失败处理

如果任意一只模型不通过，则替换该模型。

不要进入正式页面开发。

## S3：第 1 天本地可点击原型

### 目标

不接服务端、不接 AI，先跑通第一天体验。

### 页面范围

#### 1. 领养页

功能：

- 选择猫
- 选择狗
- 模型预览
- 输入名字
- 确认领养

#### 2. 首页

展示：

- 宠物
- 当前地点
- 当前动作
- 状态文字
- 下一状态时间

#### 3. 事件页

展示：

- 事件描述
- 3 到 4 个选项
- 选择结果
- 宠物决定

#### 4. 日记页

展示：

- 日期
- 固定日记
- 情绪
- 事件摘要

### 第 1 天流程

```text
选择猫或狗
→ 输入名字
→ 进入湖边小屋
→ 宠物发现蓝光
→ 用户给出建议
→ 宠物外出
→ 模拟时间推进
→ 宠物回来
→ 展示事件结果
→ 查看日记
```

### 数据存储

先使用本地 JSON 或 PlayerPrefs。

建议结构：

```text
PetProfile
PetState
EventRecord
MemoryRecord
DiaryRecord
```

### 通过标准

- 猫狗都能完成第一天
- 名字能正确显示
- 用户选择会改变结果文案
- 猫狗表达不同
- 退出重进后数据不丢
- 不接 AI 也能完整体验

### 失败处理

如果第一天流程本身不好玩，不进入后端开发。

先调整：

- 事件节奏
- 用户选择
- 宠物回归反馈
- 文案长度

不要先优化画面。

## S4：7 天本地规则版

### 目标

在 Unity 本地跑通完整 7 天，不接真实服务端和 AI。

### 操作步骤

#### 1. 建立事件 JSON

目录：

```text
event-config/chapter-01/
├── day-01.json
├── day-02.json
├── day-03.json
├── day-04.json
├── day-05.json
├── day-06.json
└── day-07.json
```

#### 2. 实现事件引擎

事件引擎负责：

- 读取配置
- 判断条件
- 获取用户选择
- 计算宠物决定
- 更新状态
- 增加道具
- 写入记忆
- 写入日记
- 生成当天结果

事件引擎不负责：

- 生成剧情大纲
- 自由改写核心事实
- 绕过规则直接决定事件结局

#### 3. 定义本地状态模型

建议最少包含：

```text
PetProfile
PetState
EventRecord
MemoryRecord
DiaryRecord
InventoryRecord
```

#### 4. 建立 7 天游玩节奏

每一天建议包含：

- 早晨状态
- 白天核心事件
- 用户选择
- 宠物外出或等待
- 状态推进
- 晚间回归
- 日记总结

#### 5. 建立分支与回忆规则

规则版需要至少支持：

- 前一天选择影响第二天文案
- 前一天获得的物品影响后续事件
- 前一天发生的关系变化影响 NPC 反应
- 宠物性格影响措辞和倾向

#### 6. 创建 7 天游玩回放

本地规则版需要支持从第 1 天推进到第 7 天，并可回看：

- 当天事件
- 当天选择
- 当天结果
- 当天日记
- 历史记忆

### 产出物

```text
event-config/chapter-01/*.json
Assets/Game/Systems/Day7RuleEngine.cs
Assets/Game/Scenes/Day7RulePlaythrough.unity
Docs/P2_7_DAY_RULE_BASED.md
```

### 通过标准

- 7 天流程能完整跑通
- 每天都有可见结果
- 选择会影响后续内容
- 记忆会影响第二天表现
- 日记能正确生成
- 不接服务端也能完整体验

### 失败处理

如果 7 天游玩节奏不成立，先改：

- 事件密度
- 事件顺序
- 文案长度
- 回归反馈
- 记忆触发频率

不要先加 AI。

## S5：Spring Boot 最小服务端

### 目标

建立最小可用服务端，接入现有数据库表，支持用户、宠物、状态、事件、记忆和日记的基础读写。

### 前置条件

- 数据库已建好
- 表结构已放在 `docs/ddl.sql`
- 连接信息已确认

```env
DB_URL=jdbc:mysql://127.0.0.1:3306/ai_pet?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai
DB_USERNAME=root
DB_PASSWORD=
```

### 操作步骤

#### 1. 创建 Spring Boot 工程

建议模块：

```text
server-java/
├── src/main/java/
├── src/main/resources/
├── src/test/java/
└── pom.xml
```

建议基础能力：

- Spring Web
- Spring Validation
- Spring JDBC 或 MyBatis
- MySQL Driver
- Lombok
- Actuator

#### 2. 对齐现有数据表

服务端直接对齐现有表：

- `user`
- `pet`
- `pet_state`
- `event_definition`
- `pet_event_record`
- `pet_memory`
- `pet_inventory`
- `npc_relation`
- `pet_diary`

不重新设计同义表，不拆分额外微服务。

#### 3. 约定核心领域对象

最小领域对象建议与表一致：

- User
- Pet
- PetState
- EventDefinition
- PetEventRecord
- PetMemory
- PetInventory
- NpcRelation
- PetDiary

#### 4. 提供最小接口

先只做 MVP 必要接口：

- 用户登录或设备注册
- 领养猫或狗
- 查询宠物当前状态
- 获取当天事件
- 提交用户选择
- 推进宠物状态
- 写入记忆
- 写入日记
- 查询 7 天游玩进度

#### 5. 复用数据库约束

逻辑上遵守现有约束：

- 一个用户只能有一只宠物
- 每只宠物每天最多一篇日记
- 事件记录需要幂等
- 记忆和库存都以宠物为中心

#### 6. 配置环境变量

建议本地使用：

```env
SPRING_PROFILES_ACTIVE=local
DB_URL=jdbc:mysql://127.0.0.1:3306/ai_pet?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai
DB_USERNAME=root
DB_PASSWORD=
```

### 产出物

```text
server-java/pom.xml
server-java/src/main/resources/application-local.yml
server-java/src/main/java/.../controller/
server-java/src/main/java/.../service/
server-java/src/main/java/.../repository/
Docs/S5_MINIMAL_SERVER.md
```

### 通过标准

- 服务端可以启动
- 可以连上现有数据库
- 可以查到用户和宠物数据
- 可以创建宠物事件记录
- 可以写入日记和记忆
- 不需要新增表就能支撑 MVP

### 失败处理

如果服务端第一版就开始膨胀，立刻收缩到：

- 单体应用
- 单数据库
- 单章节
- 单宠物
- 单用户路径

不要提前做后台管理、消息队列或复杂权限系统。

## S6：Unity 与服务端联调

### 目标

把 Unity 客户端和 Spring Boot 最小服务端打通，完成“注册 - 领养 - 获取事件 - 提交选择 - 状态推进 - 写入记忆/日记”的闭环。

### 联调原则

- 客户端只关心页面和交互
- 服务端只关心数据、状态和规则
- 事件事实由服务端确定
- UI 表达由 Unity 负责
- 出错时优先走本地兜底，不阻塞体验

### 操作步骤

#### 1. 先打通基础连接

先验证：

- Unity 能请求服务端健康检查
- 服务端能返回当前版本信息
- Unity 能收到可解析的 JSON

#### 2. 打通用户注册或设备登录

启动顺序建议：

```text
启动 Unity
→ 检查本地缓存
→ 调用设备登录接口
→ 获取 user_no
→ 保存会话
→ 进入领养或首页
```

#### 3. 打通领养流程

领养链路：

```text
选择猫或狗
→ 输入名字
→ 提交领养请求
→ 服务端创建 pet 和 pet_state
→ 返回初始状态
→ Unity 展示首页
```

#### 4. 打通当天事件获取

客户端在进入当天内容时：

```text
查询当前宠物状态
→ 请求当天事件
→ 渲染事件页
→ 选择用户选项
```

#### 5. 打通提交选择和状态推进

用户做出选择后：

```text
提交 user_choice
→ 服务端计算 pet_decision
→ 更新 pet_state
→ 写入 pet_event_record
→ 写入 pet_memory
→ 生成或更新 pet_diary
→ 返回结果
```

#### 6. 打通 7 天游玩进度

Unity 需要能查询：

- 当前天数
- 已完成事件
- 已写入日记
- 是否还有未完成选择
- 下一步应该展示什么页面

#### 7. 建立失败兜底

以下情况要降级：

- 网络请求失败
- 服务端超时
- JSON 解析失败
- 事件不存在
- 日记生成失败

兜底原则：

- 页面不空白
- 有明确错误提示
- 可以重试
- 必要时回退到本地规则版

### 产出物

```text
client-unity/Assets/Game/Networking/
server-java/src/main/java/.../api/
server-java/src/main/java/.../application/
Docs/S6_UNITY_SERVER_INTEGRATION.md
```

### 通过标准

- Unity 能成功调用服务端
- 用户登录或设备注册可用
- 领养流程能打通
- 当天事件可获取
- 选择可提交并影响结果
- 状态、记忆、日记能同步
- 出错时有可用兜底

### 失败处理

如果联调中出现大量来回改动，先冻结接口协议，优先修：

- 请求字段
- 响应字段
- 状态机边界
- 幂等键
- 错误码

不要在联调阶段临时改大规则。

## S7：AI 表达接入

### 目标

AI 只改善表达，不参与事实决策。

### 第一阶段范围

- 晚间事件回顾
- 每日日记
- 首页直接陪伴聊天
- 最近聊天上下文
- 每日最多 30 条测试期聊天回应
- 聊天候选记忆抽取
- 第 7 天成长描述

### 核心约束

- 输入只包含宠物资料、服务端生活状态、事件事实、用户建议、宠物决定、最近聊天和最多 6 条记忆
- 输出使用严格 JSON Schema
- 模型输出只影响展示文本
- 每个事件只生成并缓存一次
- AI 失败立即使用模板，不阻断或回滚事件
- token 和估算成本写入 `analytics_event`
- 聊天记录写入 `pet_chat_message`
- 每日额度写入 `ai_usage_daily`
- 服务端规则决定是否写入 `pet_memory`

### 产出物

```text
server-java/src/main/java/com/virtualaipet/ai/
server-java/src/main/java/com/virtualaipet/service/ChatMemoryExtractor.java
docs/S7_AI_CONTENT_INTEGRATION.md
pet_chat_session
pet_chat_message
ai_usage_daily
```

### 通过标准

- AI 不新增或修改结构化事实
- 猫狗表达有差异
- 无 API Key、超时或非法输出时模板可用
- 首页可以直接聊天
- 退出重进后可看到最近聊天
- 用户重要信息可形成记忆
- 聊天次数受限
- 单宠物 token 和估算成本可查询
