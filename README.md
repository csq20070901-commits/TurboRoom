# TurboRoom 校园自习预约系统

TurboRoom 是一个面向校园场地预约与线上自习的全栈项目，支持场地检索、日期与时段预约、座位选择、候补、动态签到、公告管理、线上自习室、学习计划、专注统计和可选 AI 助手。项目适合课程展示、竞赛答辩和本地部署演示。

## 功能概览

- 学生端：场地分类与楼宇筛选、开放日期查询、预约与取消、座位选择、候补、动态签到凭证、收藏、浏览记录、校园公告。
- 线上自习室：房间加入、专注计时、暂停与休息、学习目标、每日打卡、学习计划、记录分页、统计与排行榜。
- 管理端：场地、开放日期、座位、公告、用户和管理员维护；预约名单、运营数据、知识库和 AI 任务管理。
- 展示增强：用途匹配的场地封面、响应式布局、加载失败重试、重复提交保护、迟到响应保护和移动端适配。

## 技术架构

```text
Vue 3 + Vite + Pinia + Playwright
            │ HTTP JSON / SSE
Spring Boot 2 + Java 11 + Maven 多模块
            │ JDBC / Flyway
MySQL 8.0
```

- 前端：`前端/meetroom-vue`，Vue 3、Vite、Pinia、Playwright。
- 后端：`后端/studyroom-reservation`，Spring Boot、Java 11、Maven 多模块、Flyway、MySQL。
- 部署：`compose.yaml`、`deploy/Dockerfile.*`、Nginx 配置。
- 数据库：`database/dev-dump.sql` 用于全新安装；已有库使用 Flyway 迁移或 `数据库脚本/meetroom.sql`，不要重复导入初始化脚本。

## 环境要求

- JDK 11
- Maven 3.6+
- Node.js 20.19+ 或 22.12+
- MySQL 8.0.11+
- Docker Compose（可选）

## 本地运行

1. 复制环境模板：`Copy-Item .env.example .env`，填写数据库密码和 JWT 密钥。AI 默认关闭，演示 AI 时再配置供应商地址和密钥。
2. 创建数据库并导入 `database/dev-dump.sql`；已有数据库请先备份，启动后端让 Flyway 执行迁移。
3. 启动后端：

   ```powershell
   cd 后端/studyroom-reservation
   mvn spring-boot:run -pl meetroom-server -am
   ```

4. 启动前端：

   ```powershell
   cd 前端/meetroom-vue
   npm ci
   npm run dev -- --host 127.0.0.1 --port 3000
   ```

5. 浏览器打开 `http://127.0.0.1:3000`。后端默认端口为 `8888`。

## Docker Compose

```powershell
Copy-Item .env.example .env
# 编辑 .env 后执行
docker compose up --build
```

Compose 会启动 MySQL、后端和 Nginx 前端。生产环境必须修改 `DB_PASSWORD`、`JWT_SECRET`，并配置 HTTPS、上传目录和 AI 服务。

## 环境变量

模板位于 `.env.example`：

- `DB_PASSWORD`：MySQL root 密码。
- `JWT_SECRET`：至少32位随机 JWT 密钥。
- `AI_ENABLED`：是否启用 AI，默认 `false`。
- `AI_API_KEY`、`AI_BASE_URL`、`AI_MODEL`：可选 AI 供应商配置。
- `UPLOAD_PATH`、`SERVER_URL`：部署时可通过后端配置覆盖上传目录和访问地址。

不要提交 `.env`、真实密码、API 密钥、数据库备份和用户隐私数据。

## 验证命令

```powershell
# 后端单元测试和打包
cd 后端/studyroom-reservation
mvn -B verify

# 前端构建和浏览器回归
cd ../../前端/meetroom-vue
npm ci
npm run build
npm run test:ai
```

公开只读预检：`python deploy/demo_preflight.py`。完整数据检查：`python deploy/audit_data.py`。评委验收记录见 `deploy/评委演示检查清单.md` 和 `deploy/本轮评委展示检查报告.md`。

## 代码规范与提交约定

前端使用 Vue 单文件组件，保持组件职责清晰；后端按 controller、service、mapper、model 分层。提交前运行构建和相关测试，提交信息使用 `feat`、`fix`、`docs`、`test`、`chore` 等前缀。禁止提交密钥、构建产物、IDE 配置和数据库备份。

## 项目团队

项目组：TurboRoom 项目组。建议在参赛提交前，将本节补充为实际参赛成员姓名、分工和联系方式；当前仓库只保留项目级角色说明：前端交互、后端服务、数据库与部署、测试与文档。

## 评审资料

- [运行说明](运行说明.txt)
- [评委演示检查清单](deploy/评委演示检查清单.md)
- [本轮评委展示检查报告](deploy/本轮评委展示检查报告.md)
- [贡献指南](CONTRIBUTING.md)
- [MIT License](LICENSE)
