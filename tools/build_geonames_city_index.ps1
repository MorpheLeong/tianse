param(
    [Parameter(Mandatory = $true)][string]$CitiesZip,
    [Parameter(Mandatory = $true)][string]$AdminCodes,
    [Parameter(Mandatory = $true)][string]$OutputFile,
    [string]$AlternateNamesZip = ''
)

Add-Type -AssemblyName System.IO.Compression.FileSystem

function New-LocalizedNames([string]$EnglishName) {
    [pscustomobject]@{
        English = $EnglishName
        EnglishPriority = 0
        Chinese = ''
        ChinesePriority = 0
        ChineseSimplified = ''
        ChineseSimplifiedPriority = 0
        ChineseTraditional = ''
        ChineseTraditionalPriority = 0
        Japanese = ''
        JapanesePriority = 0
        Korean = ''
        KoreanPriority = 0
    }
}

function Set-LocalizedName(
    $Names,
    [string]$Language,
    [string]$Value,
    [bool]$Preferred,
    [bool]$Short
) {
    $priority = if ($Short) { 3 } elseif ($Preferred) { 2 } else { 1 }
    $field = switch ($Language) {
        'en' { 'English' }
        'ja' { 'Japanese' }
        'ko' { 'Korean' }
        'zh' { 'Chinese' }
        { $_ -in @('zh-CN', 'zh-SG') } { 'ChineseSimplified' }
        { $_ -in @('zh-TW', 'zh-HK', 'zh-MO') } { 'ChineseTraditional' }
        default { return }
    }
    $priorityField = "${field}Priority"
    if (
        [string]::IsNullOrWhiteSpace($Names.$field) -or
        $priority -gt $Names.$priorityField -or
        ($priority -eq $Names.$priorityField -and $Value.Length -lt $Names.$field.Length)
    ) {
        $Names.$field = $Value
        $Names.$priorityField = $priority
    }
}

$adminNames = @{}
$adminNamesByGeoId = @{}
foreach ($line in [System.IO.File]::ReadLines($AdminCodes, [System.Text.Encoding]::UTF8)) {
    $parts = $line.Split("`t")
    if ($parts.Length -ge 4) {
        $names = New-LocalizedNames $parts[2]
        $adminNames[$parts[0]] = $names
        $adminNamesByGeoId[$parts[3]] = $names
    }
}

$records = [Collections.Generic.Dictionary[string, object]]::new()
$order = [Collections.Generic.List[string]]::new()
$cityZip = [System.IO.Compression.ZipFile]::OpenRead($CitiesZip)
$cityEntry = $cityZip.Entries | Where-Object { $_.Name -eq 'cities15000.txt' } | Select-Object -First 1
if ($null -eq $cityEntry) { throw 'cities15000.txt was not found in the archive.' }
$cityReader = [System.IO.StreamReader]::new($cityEntry.Open(), [System.Text.Encoding]::UTF8)
try {
    while (($line = $cityReader.ReadLine()) -ne $null) {
        $fields = $line.Split("`t")
        if ($fields.Length -lt 19) { continue }
        $population = 0L
        [long]::TryParse($fields[14], [ref]$population) | Out-Null
        $featureCode = $fields[7]
        if ($population -lt 50000 -and $featureCode -notin @('PPLC', 'PPLA')) { continue }

        $id = $fields[0]
        $countryCode = $fields[8]
        $adminKey = "$countryCode.$($fields[10])"
        $adminLocalizedNames = if ($adminNames.ContainsKey($adminKey)) {
            $adminNames[$adminKey]
        } else {
            New-LocalizedNames ''
        }
        $records[$id] = [pscustomobject]@{
            Id = $id
            Names = New-LocalizedNames $fields[2]
            Latitude = $fields[4]
            Longitude = $fields[5]
            CountryCode = $countryCode
            AdminNames = $adminLocalizedNames
            Timezone = $fields[17]
            Population = $population
            SearchNames = [Text.StringBuilder]::new((@($fields[1], $fields[2], $fields[3]) -join ','))
        }
        $order.Add($id)
    }
} finally {
    $cityReader.Dispose()
    $cityZip.Dispose()
}

if ($AlternateNamesZip -and [IO.File]::Exists($AlternateNamesZip)) {
    $alternateZip = [System.IO.Compression.ZipFile]::OpenRead($AlternateNamesZip)
    $alternateEntry = $alternateZip.Entries | Where-Object { $_.Name -eq 'alternateNamesV2.txt' } | Select-Object -First 1
    if ($null -eq $alternateEntry) { throw 'alternateNamesV2.txt was not found in the archive.' }
    $alternateReader = [System.IO.StreamReader]::new($alternateEntry.Open(), [System.Text.Encoding]::UTF8)
    try {
        while (($line = $alternateReader.ReadLine()) -ne $null) {
            $fields = $line.Split("`t")
            if ($fields.Length -lt 8) { continue }
            if ($fields[2] -in @('link', 'wkdt', 'post', 'iata', 'icao', 'faac')) { continue }
            if ($fields[6] -eq '1' -or $fields[7] -eq '1') { continue }
            if ([string]::IsNullOrWhiteSpace($fields[3])) { continue }
            $record = $null
            if ($records.TryGetValue($fields[1], [ref]$record)) {
                [void]$record.SearchNames.Append(',').Append($fields[3])
                Set-LocalizedName $record.Names $fields[2] $fields[3] ($fields[4] -eq '1') ($fields[5] -eq '1')
                continue
            }
            $adminLocalizedNames = $adminNamesByGeoId[$fields[1]]
            if ($null -ne $adminLocalizedNames) {
                Set-LocalizedName $adminLocalizedNames $fields[2] $fields[3] ($fields[4] -eq '1') ($fields[5] -eq '1')
            }
        }
    } finally {
        $alternateReader.Dispose()
        $alternateZip.Dispose()
    }
}

$outputDirectory = [System.IO.Path]::GetDirectoryName($OutputFile)
[System.IO.Directory]::CreateDirectory($outputDirectory) | Out-Null
$fileStream = [System.IO.File]::Create($OutputFile)
$gzipStream = [System.IO.Compression.GZipStream]::new($fileStream, [System.IO.Compression.CompressionLevel]::Optimal)
$writer = [System.IO.StreamWriter]::new($gzipStream, [System.Text.UTF8Encoding]::new($false))
try {
    foreach ($id in $order) {
        $record = $records[$id]
        $safe = @(
            $record.Id,
            $record.Names.English, $record.Names.Chinese, $record.Names.ChineseSimplified,
            $record.Names.ChineseTraditional, $record.Names.Japanese, $record.Names.Korean,
            $record.Latitude, $record.Longitude, $record.CountryCode,
            $record.AdminNames.English, $record.AdminNames.Chinese,
            $record.AdminNames.ChineseSimplified, $record.AdminNames.ChineseTraditional,
            $record.AdminNames.Japanese, $record.AdminNames.Korean,
            $record.Timezone, $record.Population, $record.SearchNames.ToString()
        ) | ForEach-Object { ($_ -replace "`t|`r|`n", ' ').Trim() }
        $writer.WriteLine($safe -join "`t")
    }
} finally {
    $writer.Dispose()
    $gzipStream.Dispose()
    $fileStream.Dispose()
}

Write-Output "Wrote $($order.Count) city records to $OutputFile"
