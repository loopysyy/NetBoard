param(
  [switch]$Force,
  [switch]$Reset
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"

function Invoke-Json {
  param(
    [string]$Method = 'Get',
    [string]$Uri,
    [hashtable]$Headers = @{},
    $Body
  )
  $params = @{ Method = $Method; Uri = $Uri; Headers = $Headers }
  if ($null -ne $Body) {
    $json = $Body | ConvertTo-Json -Depth 6
    $params.ContentType = 'application/json; charset=utf-8'
    $params.Body = [System.Text.Encoding]::UTF8.GetBytes($json)
  }
  return Invoke-RestMethod @params
}

$port = if ($env:SERVER_PORT) { $env:SERVER_PORT } else { '8081' }
$base = if ($env:NETBOARD_BACKEND_URL) { $env:NETBOARD_BACKEND_URL } else { "http://127.0.0.1:$port" }
$adminUser = $env:NETBOARD_ADMIN_USERNAME
$adminPass = $env:NETBOARD_ADMIN_PASSWORD
$joinCode = $env:NETBOARD_JOIN_CODE

Write-Host "[seed] 后端地址: $base"

try {
  $login = Invoke-Json -Method Post -Uri "$base/api/auth/login" -Body @{ username = $adminUser; password = $adminPass }
} catch {
  Write-Error "管理员登录失败（请确认后端已启动、.env 中 NETBOARD_ADMIN_USERNAME/PASSWORD 与数据库一致）：$($_.Exception.Message)"
  exit 1
}

$headers = @{ Authorization = "Bearer $($login.token)" }
$board = Invoke-Json -Uri "$base/api/tasks" -Headers $headers

if ($board.tasks.Count -gt 0 -and -not $Force -and -not $Reset) {
  Write-Host "[seed] 看板已有 $($board.tasks.Count) 个任务，跳过演示数据写入（如需重置请使用 -Reset）。"
  exit 0
}

if ($Reset -and $board.tasks.Count -gt 0) {
  Write-Host "[seed] 正在清空现有 $($board.tasks.Count) 个任务..."
  foreach ($task in $board.tasks) {
    try {
      Invoke-Json -Method Delete -Uri "$base/api/tasks/$($task.id)?expectedVersion=$($task.version)" -Headers $headers | Out-Null
    } catch {
      Write-Warning "[seed] 删除失败「$($task.id)」: $($_.Exception.Message)"
    }
  }
  Start-Sleep -Milliseconds 300
}

# --- 演示成员：注册（PENDING）后由管理员审核通过，拿到 member id 用于任务指派 ---
$memberSpecs = @(
  @{ username = 'zhangming'; nickname = '张明'; department = '产品设计部'; email = 'zhangming@netboard.local' }
  @{ username = 'lihua';     nickname = '李华'; department = '前端研发部'; email = 'lihua@netboard.local' }
  @{ username = 'wangfang';  nickname = '王芳'; department = '交互设计部'; email = 'wangfang@netboard.local' }
  @{ username = 'zhaoqiang'; nickname = '赵强'; department = '后端研发部'; email = 'zhaoqiang@netboard.local' }
  @{ username = 'chenlei';   nickname = '陈磊'; department = '质量保障部'; email = 'chenlei@netboard.local' }
  @{ username = 'liuyang';   nickname = '刘洋'; department = '平台运维部'; email = 'liuyang@netboard.local' }
)
$memberPassword = if ($env:NETBOARD_DEMO_PASSWORD) { $env:NETBOARD_DEMO_PASSWORD } else { 'Member@2025' }

function Get-BoardUsers {
  $response = Invoke-Json -Uri "$base/api/admin/users?limit=100" -Headers $headers
  return @($response.items)
}

$userMap = @{}
foreach ($u in (Get-BoardUsers)) { $userMap[$u.username.ToLowerInvariant()] = $u }

foreach ($spec in $memberSpecs) {
  $key = $spec.username.ToLowerInvariant()
  if ($userMap.ContainsKey($key)) {
    $existing = $userMap[$key]
    if ($existing.status -eq 'PENDING') {
      $approved = Invoke-Json -Method Post -Uri "$base/api/admin/users/$($existing.id)/approve" -Headers $headers
      $userMap[$key] = $approved
      Write-Host "[seed] 已审核通过既有待审成员: $($spec.nickname) (@$($spec.username))"
    }
    continue
  }

  try {
    $registered = Invoke-Json -Method Post -Uri "$base/api/auth/register" -Body @{
      username   = $spec.username
      password   = $memberPassword
      nickname   = $spec.nickname
      joinCode   = $joinCode
      email      = $spec.email
      department = $spec.department
    }
    $approved = Invoke-Json -Method Post -Uri "$base/api/admin/users/$($registered.user.id)/approve" -Headers $headers
    $userMap[$key] = $approved
    Write-Host "[seed] 已注册并审核成员: $($spec.nickname) (@$($spec.username))"
  } catch {
    Write-Warning "[seed] 创建成员「$($spec.nickname)」失败: $($_.Exception.Message)"
  }
  Start-Sleep -Milliseconds 150
}

function Get-MemberId([string]$username) {
  $key = $username.ToLowerInvariant()
  if ($userMap.ContainsKey($key)) { return $userMap[$key].id }
  return $null
}

$today = (Get-Date).Date

$seed = @(
  # 待处理
  @{ title = '完善项目需求文档'; description = '补充功能说明、接口清单、数据结构与部署要求，并与团队确认最终版本。'; status = 'TODO'; priority = 'HIGH'; assignee = $null; offset = 2; progress = 0; tags = @('文档') }
  @{ title = '设计登录页与主界面'; description = '根据原型完成登录和首页的 UI 实现，适配 1366x768 分辨率。'; status = 'TODO'; priority = 'MEDIUM'; assignee = $null; offset = 4; progress = 0; tags = @('UI设计') }
  @{ title = '准备测试数据'; description = '生成用于功能测试的示例数据，覆盖 4 种状态与 3 种优先级。'; status = 'TODO'; priority = 'LOW'; assignee = $null; offset = 6; progress = 0; tags = @('测试') }
  @{ title = '编写部署说明'; description = '整理本地部署与局域网访问步骤，补充环境变量说明与常见问题。'; status = 'TODO'; priority = 'MEDIUM'; assignee = $null; offset = 8; progress = 0; tags = @('运维') }
  # 进行中
  @{ title = '开发看板核心功能'; description = '实现任务的增删改查、拖拽与状态管理，接入乐观锁版本校验。'; status = 'DOING'; priority = 'HIGH'; assignee = 'zhangming'; offset = 0; progress = 65; tags = @('开发', '核心') }
  @{ title = '接入 WebSocket 实时同步'; description = '实现任务变更的实时推送与多人协作，处理断线重连与 seq 补齐。'; status = 'DOING'; priority = 'HIGH'; assignee = 'zhaoqiang'; offset = 1; progress = 80; tags = @('后端') }
  @{ title = '优化前端交互体验'; description = '完善加载态、空状态与操作提示，补充键盘可达性。'; status = 'DOING'; priority = 'MEDIUM'; assignee = 'wangfang'; offset = 3; progress = 45; tags = @('前端') }
  # 待审核
  @{ title = '任务权限与成员管理模块'; description = '实现成员增删、角色权限与任务可见性，管理员审核后方可使用。'; status = 'REVIEW'; priority = 'MEDIUM'; assignee = 'lihua'; offset = 1; progress = 100; tags = @('功能') }
  @{ title = '系统设置页面'; description = '完成基础设置（看板配置、同步策略等）的只读展示与主题切换。'; status = 'REVIEW'; priority = 'LOW'; assignee = 'liuyang'; offset = 3; progress = 100; tags = @('设置') }
  # 已完成
  @{ title = '搭建项目基础框架'; description = '完成 Vue 3 + Element Plus 项目初始化，配置路由、状态管理与构建脚本。'; status = 'DONE'; priority = 'HIGH'; assignee = 'zhangming'; offset = -4; progress = 100; tags = @('基础') }
  @{ title = '配置局域网访问环境'; description = '配置开发服务器与局域网访问，验证 Vite 代理与 WebSocket 转发。'; status = 'DONE'; priority = 'MEDIUM'; assignee = 'zhaoqiang'; offset = -3; progress = 100; tags = @('环境') }
  @{ title = '设计数据库结构'; description = '完成任务、成员、日志等表结构设计，编写 Flyway 迁移脚本。'; status = 'DONE'; priority = 'MEDIUM'; assignee = 'chenlei'; offset = -2; progress = 100; tags = @('数据库') }
)

$created = 0
foreach ($item in $seed) {
  $dueDate = $today.AddDays($item.offset).ToString('yyyy-MM-dd')
  $assigneeId = Get-MemberId $item.assignee
  $body = @{
    title       = $item.title
    description = $item.description
    status      = $item.status
    priority    = $item.priority
    dueDate     = $dueDate
    progress    = $item.progress
    tags        = @($item.tags)
  }
  if ($assigneeId) { $body.assigneeUserId = $assigneeId }

  try {
    Invoke-Json -Method Post -Uri "$base/api/tasks" -Headers $headers -Body $body | Out-Null
    $created++
    Write-Host "[seed] 已创建: $($item.status.PadRight(5)) $($item.title)"
  } catch {
    Write-Warning "[seed] 创建失败「$($item.title)」: $($_.Exception.Message)"
  }
  Start-Sleep -Milliseconds 120
}

$memberNames = (Get-BoardUsers | Where-Object { $_.role -eq 'MEMBER' -and $_.status -eq 'ACTIVE' } | ForEach-Object { "$($_.nickname) (@$($_.username))" }) -join '、'
Write-Host "[seed] 完成，共创建 $created 个演示任务。"
Write-Host "[seed] 已激活成员：$memberNames"
Write-Host "[seed] 成员演示密码：$memberPassword（仅用于本地课堂演示）"