# Flutter 商业首页设计 QA

**参考：** `docs/design/PRODUCT_COMMERCIAL_PROTOTYPE.png`  
**实现：** `docs/screenshots/flutter-home-430x932.png`  
**视口：** 430 × 932  
**同屏对照：** `docs/design/PRODUCT_COMMERCIAL_HOME_COMPARISON.png`

## 对照结论

- 布局：保持参考稿的顶部问候、大面积宠物主体、状态标签、近期事件、当前剧情、快捷聊天和底部导航层级。
- 视觉：奶油背景、暖白/浅紫卡片、紫色主操作、圆角和轻阴影已统一到 Design Tokens。
- 字体：使用系统中文字体，430px 宽度下无乱码、异常截断或不可读的紧凑行距。
- 资源：按用户最终要求使用真实 `pet.riv`，没有用截图、CSS 图形或同一资源冒充另一种宠物。与参考稿 3D 猫外观的差异是明确的资源替换，不是实现遗漏。
- 响应式：430×932 下 Safe Area、底部导航、输入框、长中文和 Rive 裁切均未重叠；项目锁定竖屏。
- 交互：四栏导航、领养、聊天、日记和个人中心使用真实本地服务；会员、商店和语音明确标为 Preview。
- 可访问性：Rive 内部未作者化的 semantics 已排除，外层提供稳定中文标签；启用 Web accessibility 后无新增 error/warn。

## 迭代记录

1. 初版视觉截图发现测试字体被 Flutter golden 的 Ahem 替换，弃用该截图和临时字体，改用真实浏览器字体截图。
2. 真浏览器联调发现 CORS OPTIONS 被 Bearer 拦截，后端增加预检旁路和测试。
3. 聊天历史中 `null requestId == null sendingRequestId` 导致已完成消息显示“发送中”，增加非空判断和 Widget 断言。
4. Rive 在启用 Web accessibility 时出现内部空 semantics，改为 `ExcludeSemantics` + 外层稳定标签，复查无新错误。
5. 用户最终要求统一宠物，移除猫狗选择和“即将开放”卡片，仅保留服务端内部兼容字段。

**final result: passed**

该 PASS 仅表示 430×932 的设计/交互 QA 通过；P0 总体验收仍受 iOS/Android 本机构建环境门禁限制。
