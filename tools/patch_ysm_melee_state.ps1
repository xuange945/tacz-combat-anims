# -*- coding: utf-8 -*-
# 把 YSM 模型 tac.animation.json 里的 tac:melee:<type> 片段改成「不摆任何姿势」（bones 为空），
# 这样 YSM 内置 TaCZ 支持在 tac_is_melee（= getSynMeleeCoolDown() > 0）时虽然进入 melee 状态，
# 但不会再去摆「手持重武器」那套 tac:hold:<type> 姿势，身体姿态交回模型自己的动画控制器，
# 让枪包自己的近战动画完整显示。
# 用法： -Mode empty（默认，不摆姿势） | -Mode hold（复制 tac:hold:<type> 姿势）| -Revert（从 .bak 还原）
param(
    [ValidateSet('empty', 'hold')][string]$Mode = 'empty',
    [switch]$Revert,
    [switch]$DryRun
)
$ErrorActionPreference = 'Stop'

function Get-BlockRange([string]$text, [string]$name) {
    $m = [regex]::Match($text, '"' + [regex]::Escape($name) + '"\s*:\s*\{')
    if (-not $m.Success) { return $null }
    $open = $text.IndexOf('{', $m.Index)
    $depth = 0; $inStr = $false; $esc = $false
    for ($i = $open; $i -lt $text.Length; $i++) {
        $c = $text[$i]
        if ($inStr) {
            if ($esc) { $esc = $false }
            elseif ($c -eq '\') { $esc = $true }
            elseif ($c -eq '"') { $inStr = $false }
            continue
        }
        if ($c -eq '"') { $inStr = $true; continue }
        if ($c -eq '{') { $depth++ }
        elseif ($c -eq '}') {
            $depth--
            if ($depth -eq 0) { return [pscustomobject]@{ Start = $open; Length = ($i - $open + 1) } }
        }
    }
    return $null
}

$models = @('卡莉', '默克林福')
$root = 'E:\SteamLibrary\steamapps\common\.minecraft\versions\测试\config\yes_steve_model\custom'
$types = @('rifle', 'pistol', 'rpg')
$enc = New-Object System.Text.UTF8Encoding($false)

foreach ($mo in $models) {
    $file = Join-Path $root "$mo\animations\tac.animation.json"
    $bak = "$file.bak"
    if (-not (Test-Path -LiteralPath $file)) { Write-Output "[$mo] 缺少 tac.animation.json，跳过"; continue }

    if ($Revert) {
        if (-not (Test-Path -LiteralPath $bak)) { Write-Output "[$mo] 没有备份，跳过"; continue }
        if (-not $DryRun) {
            Copy-Item -LiteralPath $bak -Destination $file -Force
            Remove-Item -LiteralPath $bak -Force
        }
        Write-Output "[$mo] 已从备份还原"
        continue
    }

    $text = [IO.File]::ReadAllText($file, [Text.Encoding]::UTF8)
    $nl = if ($text.Contains("`r`n")) { "`r`n" } else { "`n" }
    $before = $text.Length
    $changed = @()
    foreach ($ty in $types) {
        $melee = Get-BlockRange $text "tac:melee:$ty"
        if (-not $melee) { Write-Output "[$mo] tac:melee:$ty 不存在"; continue }
        if ($Mode -eq 'empty') {
            $newBlock = '{' + $nl +
                "`t`t`t" + '"loop": "hold_on_last_frame",' + $nl +
                "`t`t`t" + '"animation_length": 0.75,' + $nl +
                "`t`t`t" + '"bones": {}' + $nl +
                "`t`t" + '}'
        } else {
            $hold = Get-BlockRange $text "tac:hold:$ty"
            if (-not $hold) { Write-Output "[$mo] 缺 tac:hold:$ty，跳过"; continue }
            $holdText = $text.Substring($hold.Start, $hold.Length)
            $bones = Get-BlockRange $holdText 'bones'
            if (-not $bones) { Write-Output "[$mo] tac:hold:$ty 没有 bones，跳过"; continue }
            $bonesText = $holdText.Substring($bones.Start, $bones.Length)
            $newBlock = '{' + $nl +
                "`t`t`t" + '"loop": "hold_on_last_frame",' + $nl +
                "`t`t`t" + '"animation_length": 0.75,' + $nl +
                "`t`t`t" + '"bones": ' + $bonesText + $nl +
                "`t`t" + '}'
        }
        $text = $text.Substring(0, $melee.Start) + $newBlock + $text.Substring($melee.Start + $melee.Length)
        $changed += ("tac:melee:{0}: {1} -> {2} chars" -f $ty, $melee.Length, $newBlock.Length)
    }
    if ($changed.Count -eq 0) { Write-Output "[$mo] 无改动"; continue }
    try { $null = $text | ConvertFrom-Json } catch { Write-Output "[$mo] JSON 校验失败，未写入：$($_.Exception.Message)"; continue }
    if ($DryRun) {
        Write-Output "[$mo] DRY-RUN 通过 mode=$Mode（$before -> $($text.Length) chars）"
    } else {
        if (-not (Test-Path -LiteralPath $bak)) { Copy-Item -LiteralPath $file -Destination $bak -Force }
        [IO.File]::WriteAllText($file, $text, $enc)
        Write-Output "[$mo] 已写入 mode=$Mode（$before -> $($text.Length) chars），备份：$bak"
    }
    $changed | ForEach-Object { Write-Output "    $_" }
}
