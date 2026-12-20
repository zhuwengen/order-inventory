param([switch]$Offline, [switch]$Application, [switch]$HotKey)
$ErrorActionPreference = 'Stop'
if ($Application -and $HotKey) { throw '请分别运行应用恢复实验和热点重建实验。' }
$docker = (Get-Command docker.exe -ErrorAction SilentlyContinue).Source
if (-not $docker) { $docker = "$env:LOCALAPPDATA\Programs\DockerDesktop\resources\bin\docker.exe" }
if (-not (Test-Path -LiteralPath $docker)) { throw '找不到 Docker，请启动 Docker Desktop 并确认命令路径。' }

# 每次只使用新容器的随机本机端口，不读取现有应用和数据库配置。
$mysql = $null
$redis = $null
$env:L09_PASSWORD = [guid]::NewGuid().ToString('N')
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $mysql = & $docker run --rm -d -p 127.0.0.1::3306 -e MYSQL_RANDOM_ROOT_PASSWORD=yes -e MYSQL_DATABASE=lesson09 -e MYSQL_USER=lesson09 -e "MYSQL_PASSWORD=$env:L09_PASSWORD" mysql:8.0
    if ($LASTEXITCODE -ne 0) { throw '临时 MySQL 启动失败' }
    $redis = & $docker run --rm -d -p 127.0.0.1::6379 redis:7.0-alpine redis-server --requirepass $env:L09_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw '临时 Redis 启动失败' }
    $env:L09_MYSQL_PORT = (& $docker port $mysql 3306/tcp).Split(':')[-1]
    $env:L09_REDIS_PORT = (& $docker port $redis 6379/tcp).Split(':')[-1]
    Write-Host '等待临时 MySQL 就绪，随后执行第 09 课实验。'
    $ready = $false
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        & $docker exec $mysql sh -c 'MYSQL_PWD=$MYSQL_PASSWORD mysql -h127.0.0.1 -ulesson09 lesson09 -e status >/dev/null 2>&1'
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 1
    }
    if (-not $ready) { throw '临时 MySQL 就绪超时' }
    # 每轮只运行一套实验，确保 Redis 计数不受其他用例干扰。
    $testName = if ($HotKey) { 'StockHotKeyIT' } elseif ($Application) { 'StockHttpIT' } else { 'StockCacheLabIT' }
    # 保证 Java 17 下测试报告与项目 Logback 的中文日志编码一致。
    $options = @('-B', '-ntp', "-Dtest=$testName", '-DargLine=-Dfile.encoding=UTF-8', 'test')
    if ($Offline) { $options = @('-o') + $options }
    & .\mvnw.cmd @options
    if ($LASTEXITCODE -ne 0) { throw '实验未通过，请核对上方测试输出。' }
} finally {
    # 只清理这次 docker run 返回的容器；镜像和用户的其他容器保留。
    foreach ($id in @($redis, $mysql)) {
        if ($id -match '^[0-9a-f]{64}$') { & $docker rm -f -v $id | Out-Null }
    }
    Remove-Item Env:L09_PASSWORD, Env:L09_MYSQL_PORT, Env:L09_REDIS_PORT -ErrorAction SilentlyContinue
    Pop-Location
}
