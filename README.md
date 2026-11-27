# HOOPS 篮球场地预约

球友在同一张日历上挑场地和连续时段，用模拟余额预约，取得入场券；到场后可以给服务台出示预约码，也可以自己扫描场地屏。服务台、会员和运营统计共用一套订单，不是三份展示数据。

## 先跑起来

**本次交付已包含可执行 JAR。** Windows 双击根目录的 `start.cmd`，打开 **http://127.0.0.1:18666/**。运行成品只需 JDK 17；不需要单独启动 Vite、安装 npm 依赖或配置 MySQL。窗口里按 `Ctrl+C` 停止。脚本会检测端口，不会替你关闭其他项目。

- 球友：`demo` / `123456`。查看我的预约、余额、评价、信用记录。
- 管理员：`admin` / `admin123`。登录后进入运营概览；左侧菜单有排期、订单、核销、场地、会员、公告、评价和独立大屏。
- 新注册的账户余额为 0。在个人中心模拟充值，或从预约确认页去充值，成功后会带回原来的场地、日期和时段，**不会自动下单**。

也可以手动启动。请从 `backend` 运行，以便沿用同一个文件数据库：

```powershell
cd backend
java '-Dfile.encoding=UTF-8' '-Duser.timezone=Asia/Shanghai' -jar target/hoops-arena.jar
```

默认使用 `backend/data/court.mv.db`。只在空库首次启动时生成 7 块场地、示例球友、历史与近期预约、评价和账本；后续启动不会重置数据。演示排期以**首次建库日期**生成，隔日再用可自己新增预约，不必删除数据库。

**本机运行截图：** [首页与 3D 球场](docs/previews/home.png) · [预约日历](docs/previews/calendar.png) · [球馆数据大屏](docs/previews/arena.png)。

## 三分钟体验

1. **选场**：从首页拖动 3D 球场、点画面试投篮。打开任意场地，查看材质、设施、评分和排期。点单个空闲小时，进入日历后可继续点选或拖选相邻小时；维护时段不能下单。
2. **验票与退款**：确认总价后从模拟余额扣款。进入「我的预约」查看票根；开场前点「取消预约」会先显示预计退款和信用影响。取消后时段释放、余额流水可查。
3. **签到**：用另一个浏览器或无痕窗口登录另一角色。管理员进「前台签到」，扫球友的 **BK 入场码**；或打开「场地签到屏」，让球友进「扫码签到」识别 **CK 动态场地码**。两种方式择一，同一场次不重复加分。没有摄像头可识别二维码图片或输入码面文字。
4. **看运营**：管理端「数据大屏」可切换近 7 / 30 / 90 天。热力图能在「按场地」和「按星期」之间切换，配合场地排行、时段偏好和逐日营收判断哪些场地、哪些时段更紧张。

**规则（默认）**：今天至未来第 7 天可约；一次最多连续 4 小时。工作日 18:00 起、周末全天按高峰价。距开场至少 2 小时取消全额退回，否则开场前取消退 50% 并扣 5 分；管理员因场馆原因取消全额退款、不扣分。开场前 60 分钟开放签到，开场 30 分钟后截止；签到奖励 2 分（最高 100），超时未签到记爽约、扣 10 分，低于 60 分不能预约。规则来源为 `application.yml` 和 `/api/public/rules`。

## 实现与口径

- **前端**：Vue 3、Vite、Pinia、Vue Router、Element Plus。Three.js 与 OrbitControls 在本地生成球场；ECharts 绘制趋势与热力图；GSAP 负责标题、投篮和数值动效；`qrcode` / `html5-qrcode` 分别生成和识别两种凭证。字体与图形资产随包提供，不需要在线地图或模型服务。
- **后端**：Java 17、Spring Boot 3、MyBatis-Plus、JDBC、BCrypt、JWT。公开浏览、球友和管理员的写权限在后端检查。前端构建进 Spring 静态资源，收藏或刷新详情页也能用。
- **防止重复**：场地、日期、小时的唯一约束阻止双订；账户行锁防止同一球友同时占两块场地。预约、时段、扣款及流水在同一事务提交。充值、下单与取消使用 `Idempotency-Key`（UUID）及 `X-Request-Time`（Unix 秒，±60 秒）；相同意图重试不重复记账，不同内容复用同一编号会被拒绝。
- **状态**：待使用 → 进行中 → 已完成；待使用亦可转为已取消或爽约。定时任务每分钟结算，核销接口也独立校验截止点；不因任务尚未执行而放行过期签到。场地码默认每 30 秒更新，允许前一个时间窗口以容忍跨秒扫描；它不是地理定位证明。
- **统计**：周期总营收为有效预约金额加取消扣费；逐日预约营收和场地营收排行不含取消费。按星期热力图显示累计预约小时；按场地热力图以**该场地该小时的预约天数 / 周期天数**计算，不把预约占用率解释成实际到场率。利用率依据当前营业配置，不重建历史营业时间变更。
- **数据表**：`sys_user`（账户）→ `booking`（订单）→ `booking_slot`（小时占用）和 `review`（每单最多一条）。`court` 保存价格与营业时间；`wallet_log`、`credit_log` 保存账户变动；`money_receipt` 保存幂等回执；`notice` 保存公告。

## 开发、打包与验证

开发环境：JDK 17、Maven 3.6.3 或以上、Node.js 22、npm。`build.ps1` 先构建前端，再执行后端测试和打包，输出 `backend/target/hoops-arena.jar`。修改源码后应重新构建；运行中的同名 JAR 请先正常退出。

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
powershell -ExecutionPolicy Bypass -File .\start.ps1
```

需热更新时，从 `frontend` 执行 `npm ci`、`npm run dev`，打开 `http://localhost:5199/`；开发代理默认访问 `127.0.0.1:18666`，可由 `VITE_API_TARGET` 覆盖。

```powershell
# 后端集成测试：每套上下文使用独立 H2 内存库，不触碰已有数据
mvn -f backend/pom.xml test

# 浏览器端到端检查：自启打包版 + 随机端口 + 独立内存库，完成后退出
python -m pip install playwright
python -m playwright install chromium
python checks/browser_acceptance.py

# 可选：使用指定的 MySQL 二进制启动独立临时实例，不连接已有 MySQL 服务
python checks/mysql_smoke.py --mysql-bin 'C:\Program Files\MySQL\MySQL Server 5.7\bin'
```

本轮通过 **61 个后端集成用例**（包括并发抢订、金额精度、幂等、账务回滚、核销截止和利用率口径）；浏览器覆盖 21 个不同地址及跨角色操作，包括从签到屏图片实际解码后签到、连续前台核销、评价、公告和窄屏检查。摄像头实物采集仍需在目标设备上验收。

## 连接自己的 MySQL

MySQL 与 H2 是**独立数据源**，切换配置不会自动迁移已有记录。已使用 **MySQL Community Server 5.7.44** 的隔离临时实例验证中文写入、初始化、充值重放、预约、退款和流水；未在本次验收中运行 MySQL 8。先创建 UTF-8 数据库，给应用账户分配该库所需权限（首次初始化需要建表权限）：

```sql
CREATE DATABASE court_booking CHARACTER SET utf8mb4;
```

```powershell
$env:DB_PROFILE = 'mysql'
$env:DB_HOST = '127.0.0.1'
$env:DB_PORT = '3306'
$env:DB_USER = 'court_app'
$env:DB_PASSWORD = '<数据库密码>'
.\start.cmd
```

首次运行默认建演示数据。已有正式账户/自行引导管理员的环境可设置 `SEED_DEMO=false` 禁止建演示账号。JAR 默认仅绑定本机，H2 网页控制台默认关闭。不固定 `APP_JWT_SECRET` 时重启后需重新登录；需要保持登录状态时使用独立的随机密钥（至少 32 字节），不要提交到源码。

**交付边界**：钱包是模拟余额，不接银行、微信或支付宝。摄像头需通过 localhost 或 HTTPS 访问并授权；手机访问局域网普通 HTTP 时请用手动或图片识别。正式对外部署前应更换演示账号、停用公开演示入口，部署 HTTPS 并设置数据库备份与密钥。
