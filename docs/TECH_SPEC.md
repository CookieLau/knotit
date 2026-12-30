# 结绳记（Knot It）技术架构与工程规范（Tech Spec v1.2 · 开发交接定稿）

---

## 1. 技术栈选型（Recommended Tech Stack）

- **开发语言与最低版本**：Kotlin `2.0+` | `minSdk = 26` (Android 8.0) | `targetSdk = 35` (Android 15+)
- **UI 框架**：**Jetpack Compose**（基于 Material 3 无样式基础骨架 + 自定义 `KnotTheme` Token 系统与 `Canvas` 绳结渲染引擎）
- **架构模式**：MVVM / MVI + Clean Data Layer（**Local-First 本地优先单一数据源架构**）
- **本地持久化**：**Room (SQLite)**（核心业务数据唯一真相源 SSOT）+ **Jetpack DataStore (Preferences)**（用户偏好：周起始日、主题、同步开关、最近同步游标）
- **依赖注入**：Hilt（或 Koin）
- **认证与云后端**：
  - Google 登录：**Android Credential Manager API** (`androidx.credentials` + `googleid`) 获取 Google ID Token，零自建验证码服务器。
  - 云服务 SDK：**Supabase Kotlin Multiplatform / Android SDK (`supabase-kt`)** —— 使用 `Auth (GoTrue)`、`Postgrest`、`Storage` 三大模块。
- **图片压缩与加载**：Android 原生 `BitmapFactory` + `Bitmap.CompressFormat.WEBP_LOSSY` (API 30+) / `WEBP` (API 26-29) 自适应二分压缩管线 + **Coil 3** 图片加载。
- **后台任务与提醒**：**WorkManager**（后台增量云同步、每日定时检查断签/到期事件并发送本地通知）+ `NotificationManager`。
- **桌面小组件**：**Jetpack Glance (`glance-appwidget`)** + **离屏 `android.graphics.Canvas` 抗锯齿 `Bitmap` 渲染器**（解决 Android RemoteViews 不支持复杂贝塞尔曲线绳结与回环蜿蜒绳的限制，确保桌面组件达到与 App 内完全一致的东方雅致画质）。

---

## 2. 全面屏适配强制工程规范（Edge-to-Edge Checklist）

> **背景**：Android 15 (API 35) 起系统强制开启 Edge-to-Edge。此前常见的“上下内容溢出、顶到挖孔摄像头或被底部手势条遮挡”均源于未正确消费 `WindowInsets`。后续代码开发必须 100% 遵守以下铁律：

1. **Activity 级沉浸初始化**：
   - 在 `MainActivity.onCreate` 中显式调用 `enableEdgeToEdge(statusBarStyle = ..., navigationBarStyle = ...)`。
   - 根据当前生效的主题（`宣纸晨光` 浅色 vs `烛光夜读` 暖暗色）动态传入 `SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)` 或 `SystemBarStyle.dark(Color.TRANSPARENT)`，确保宣纸浅底配深色状态栏图标、烛光暗底配浅色状态栏图标，且背景色 100% 延伸至屏幕上下物理边界。
   - `AndroidManifest.xml` 中配置 `android:windowSoftInputMode="adjustResize"`，确保软键盘弹起时 `WindowInsets.ime` 正常传递。
2. **禁止硬编码安全区高度**：
   - **严禁**在任何页面写死 `padding(top = 24.dp)` 或 `padding(bottom = 48.dp)` 充当系统栏留白。
3. **分层精确消费 `WindowInsets`**：
   - **首页渐变头部**：外层背景 `Box` **不加** `statusBarsPadding()`（让暖色渐变与绳结暗纹直接通铺到屏幕最顶端状态栏背后），仅对内部的欢迎语文案容器添加 `Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))`（同时避开状态栏与异形屏挖孔 `displayCutout`）。
   - **日历页与我的页顶栏**：顶栏背景通铺，标题与右上角 `周/月/年` 切换控件应用 `Modifier.statusBarsPadding().displayCutoutPadding()`。
   - **底部三栏导航栏（Bottom Bar）**：导航栏容器背景延伸至屏幕最底端，内部图标与文字行应用 `Modifier.navigationBarsPadding()`，兼容全面屏手势小白条（Gesture Navigation）与传统三键导航（3-Button Navigation）。
   - **记录与流水抽屉（ModalBottomSheet）**：统一显式设置 `Modifier.navigationBarsPadding().imePadding()`，不设顶部关闭按钮（遵循点击遮罩 Scrim 或下滑手势自动保存并关闭的平台惯例），保证输入备注弹起软键盘时输入区平稳托起，绝不溢出或被键盘遮盖。

---

## 3. 本地优先（Local-First）数据架构与表设计

### 3.1 为什么必须采用 Local-First？
1. **免登录即开即用**：GitHub 下载 APK 的用户无需绑定任何账号即可离线完整使用全部打结、日历、小组件与本地备份能力。
2. **免疫 Supabase 免费版 7 天休眠隐患**：Supabase Free Plan 连续 7 天无请求会自动休眠。采用 Room 作为唯一 UI 数据源后，即便无网或云端处于休眠/波动状态，App 启动、打结与桌面组件交互延迟恒为 **0ms（纯本地事务）**，绝不因网络异常阻塞用户。

### 3.2 核心实体模型（Room & Supabase 对齐 Schema）

所有业务表统一采用客户端生成的 **`UUID v4`** 作为主键，并携带 `updated_at`（UTC 毫秒/ISO 时间戳）、`deleted_at`（软删除墓碑时间戳，支持多端同步“解结”与删除事件）及 `sync_status`（仅本地字段：`PENDING` / `SYNCED`）。

```mermaid
erDiagram
    EVENTS ||--o{ EVENTS : "parent_id (一级包含二级)"
    EVENTS ||--o{ KNOT_LOGS : "event_id"
    KNOT_LOGS ||--o{ KNOT_PHOTOS : "log_id"

    EVENTS {
        uuid id PK
        uuid user_id "本地未登录为 null，登录后回填"
        uuid parent_id FK "null 为一级事件，非 null 为二级事件"
        string name "事件名称"
        string color_key "色板键名 01..12 或自定义 Hex"
        string cadence_type "INHERIT | CONTINUOUS | PERIODIC | OBSERVATION | ANNIVERSARY"
        int threshold_days "断签阈值天数 N 或周期天数 N"
        string anchor_date "纪念日锚点 MM-DD 或 YYYY-MM-DD"
        int remind_advance_days "纪念日提前提醒天数"
        boolean reminder_enabled "是否启用提醒"
        int sort_order "排序权重"
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at "软删除时间"
    }

    KNOT_LOGS {
        uuid id PK
        uuid user_id
        uuid event_id FK "指向直接打结的一级或二级事件"
        timestamp occurred_at "发生/开始精确时间（支持历史补结）"
        timestamp ended_at "可选结束精确时间（null 表示单时间点记录）"
        string local_date "发生日历日期 YYYY-MM-DD（按打结时本地时区固化，防跨时区漂移）"
        boolean pending_sub_selection "桌面组件对含子项一级大类快捷系结时为 true，进 App 选定二级后置 false"
        string note "可选文字说明（<=500字）"
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at "解结软删除时间（3秒撤销期内可恢复）"
    }

    KNOT_PHOTOS {
        uuid id PK
        uuid user_id
        uuid log_id FK
        string local_uri "本地私有目录相对路径 photos/{id}.webp"
        string remote_path "Supabase Storage 路径 {user_id}/{log_id}/{id}.webp"
        int size_bytes "压缩后字节数（<= 102400）"
        int width
        int height
        int sort_order "0..2（单条最多3张）"
        timestamp created_at
        timestamp deleted_at
    }
```

> **关键设计细节 —— `local_date` 固化字段**：
> 日历打卡类应用若仅存 UTC 时间戳，用户出国旅行跨时区时会导致历史某天的绳结“漂移”到前一天或后一天！因此在打结/补结瞬间同时写入精确 `occurred_at` 与当时的本地日历日 `local_date ("YYYY-MM-DD")`，所有周绳、月绳、年历聚合均按 `local_date` 索引，查询极快且永不跨时区错位。

---

## 4. Supabase 云端配置、RLS 安全策略与完整 SQL

由于 GitHub 公开 APK 中包含 Supabase `Project URL` 与 `anon public key`，**必须在数据库与 Storage 层强制开启 Row Level Security (RLS)**，从物理底层确保任何登录用户只能访问 `auth.uid() = user_id` 的自有数据。

以下 SQL 可在后续搭建 Supabase 项目时直接在 SQL Editor 执行：

```sql
-- 1. 用户档案表（同步昵称）
create table public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    display_name text not null default '',
    updated_at timestamptz not null default now()
);
alter table public.profiles enable row level security;

create policy "Users manage own profile"
    on public.profiles for all
    using (auth.uid() = id)
    with check (auth.uid() = id);

-- 2. 事件表（一级与二级自关联）
create table public.events (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    parent_id uuid references public.events(id) on delete cascade,
    name text not null,
    color_key text not null,
    cadence_type text not null,
    threshold_days integer,
    anchor_date text,
    remind_advance_days integer default 0,
    reminder_enabled boolean not null default false,
    sort_order integer not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);
create index idx_events_user_updated on public.events(user_id, updated_at);
alter table public.events enable row level security;

create policy "Users manage own events"
    on public.events for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 3. 结绳记录表
create table public.knot_logs (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    event_id uuid not null references public.events(id) on delete cascade,
    occurred_at timestamptz not null,
    ended_at timestamptz check (ended_at is null or ended_at >= occurred_at),
    local_date char(10) not null,
    pending_sub_selection boolean not null default false,
    note text not null default '',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);
create index idx_knot_logs_user_updated on public.knot_logs(user_id, updated_at);
create index idx_knot_logs_user_date on public.knot_logs(user_id, local_date);
create index idx_knot_logs_pending_triage on public.knot_logs(user_id)
    where pending_sub_selection = true and deleted_at is null;
alter table public.knot_logs enable row level security;

create policy "Users manage own knot_logs"
    on public.knot_logs for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 4. 记录关联图片元数据表
create table public.knot_photos (
    id uuid primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    log_id uuid not null references public.knot_logs(id) on delete cascade,
    remote_path text not null,
    size_bytes integer not null check (size_bytes <= 153600), -- 服务端硬限制 <= 150KB 防恶意刷空间
    width integer not null,
    height integer not null,
    sort_order smallint not null check (sort_order between 0 and 2),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);
create index idx_knot_photos_user_updated on public.knot_photos(user_id, updated_at);
alter table public.knot_photos enable row level security;

create policy "Users manage own knot_photos"
    on public.knot_photos for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 5. 私有 Storage Bucket（限制单文件 <= 150KB 且仅允许 image/webp）
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('knot-photos', 'knot-photos', false, 153600, array['image/webp'])
on conflict (id) do update
set public = false, file_size_limit = 153600, allowed_mime_types = array['image/webp'];

create policy "Users access own folder in knot-photos"
    on storage.objects for all
    using (
        bucket_id = 'knot-photos'
        and auth.uid()::text = (storage.foldername(name))[1]
    )
    with check (
        bucket_id = 'knot-photos'
        and auth.uid()::text = (storage.foldername(name))[1]
    );
```

---

## 5. 图片 WebP `<= 100 KB` 端侧压缩与同步管线

为使 Supabase 免费版 `1 GB` 存储可容纳约 **8,000 ~ 10,000 张**图文记录照片，同时保证手机上查看皮疹细节/日常留影依然清晰，端侧选图后执行以下三步确定性压缩：

1. **采样解码与方向校正**：读取 EXIF 旋转角并校正，使用 `inSampleSize` 预降采样避免大图 OOM，将长边等比缩放至 **`maxDimension = 1280px`**（若原图长边 `< 1280px` 则保持原尺寸）。
2. **自适应质量阶梯编码（WebP）**：
   - 从初始质量 `quality = 80` 开始编码为 WebP 字节数组。
   - 若结果 `> 100 * 1024 Bytes`，以步长 `-10` 递减质量（最低至 `quality = 45`）。
   - 若在 `quality = 45` 时极端高频纹理图仍 `> 100 KB`，将长边进一步缩放至 `960px` 并以 `quality = 65` 输出，确保 **100% 落入 `<= 100 KB` 阈值**。
3. **存储与按需同步**：
   - 压缩后的 `.webp` 立即写入应用沙盒私有目录 `filesDir/photos/{photo_id}.webp`，清除原始相册临时缓存。
   - 若用户已登录 Google **且**设置中开启了「同步图文记录中的压缩照片」，后台同步器才将 `.webp` 上传至 `knot-photos/{user_id}/{log_id}/{photo_id}.webp`；下载同步时按需懒加载并缓存在本地 `filesDir/photos/`。

---

## 6. 双向增量同步、防休眠与本地备份协议

### 6.1 双向增量同步流程（Delta Sync + LWW）
1. **首次登录合并**：用户在离线使用一段时间后首次登录 Google 时，将本地所有 `user_id == null` 的记录归属至当前 `auth.uid()` 并标记 `PENDING` 批量上推，同时拉取云端已有历史按 UUID 合并，绝不覆盖清空本地已有成果。
2. **日常增量同步**：
   - **Push**：查询本地 `sync_status == PENDING` 的 `events` → `knot_logs` → `knot_photos`（严格按外键拓扑顺序）执行 `upsert`。
   - **Pull**：按本地保存的 `last_sync_timestamp` 拉取 `updated_at > last_sync_timestamp` 的云端变更（含 `deleted_at != null` 的软删除记录），采用 **Last-Write-Wins (`updated_at` 较新者胜出)** 写入 Room，并触发桌面 Widgets 刷新。
3. **免费版 7 天无活动休眠防护**：
   - 当同步捕获到连接超时或 `5xx / Project Paused` 错误时，静默保留本地 `PENDING` 状态不报错弹窗打扰日常使用，仅在「我的」页同步状态栏温和显示“云端暂未连接，所有记录已安全保存在本机”。
   - 仓库可附带一个可选的 GitHub Actions 定时工作流（每 5 天向 Supabase 健康检查端点发送一次匿名 `HEAD` 请求），防止实例因超过 7 天无人同步而自动休眠。

### 6.2 本地导入导出格式（ZIP & CSV）
- **完整备份包 `knotit_backup_YYYYMMDD.zip`**：
  - `manifest.json`：备份格式版本号 `schema_version: 1`、导出时间、应用版本。
  - `data.json`：包含 `events`、`knot_logs`、`knot_photos` 完整无损数组（不含软删除项）。
  - `photos/` 目录：打包全部本地 `.webp` 图像文件。
  - *导入逻辑*：校验 `manifest.json` 后按 UUID 执行幂等合并（已存在且 `updated_at` 更新的记录保留较新版本），并将照片复制回 `filesDir/photos/`。
- **可读表格 `knotit_records_YYYYMMDD.csv`**：
  - 带 UTF-8 BOM 头（兼容 Excel/WPS 直接打开不乱码），字段列：`日期,开始时间,结束时间,一级事件,二级事件,待归类状态,节律类型,文字说明,含图片数量`。
