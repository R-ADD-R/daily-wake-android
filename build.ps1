param(
    [string] $SdkRoot = $env:ANDROID_HOME,
    [string] $JavaHome = $env:JAVA_HOME,
    [string] $AndroidJar,
    [string] $BuildTools,
    [Parameter(Mandatory)] [string] $Keystore,
    [string] $KeyAlias = 'dailywake',
    [string] $Output = 'build/DailyWake.apk'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$sourceRoot = $PSScriptRoot

if (!$AndroidJar) {
    if (!$SdkRoot) { throw 'Set ANDROID_HOME or pass -SdkRoot or -AndroidJar.' }
    $AndroidJar = Join-Path $SdkRoot 'platforms/android-36/android.jar'
}
if (!$BuildTools) {
    if (!$SdkRoot) { throw 'Set ANDROID_HOME or pass -SdkRoot or -BuildTools.' }
    $BuildTools = Join-Path $SdkRoot 'build-tools/36.0.0'
}
if (!$JavaHome) { throw 'Set JAVA_HOME or pass -JavaHome for a JDK 17 installation.' }
$AndroidJar = (Resolve-Path -LiteralPath $AndroidJar).Path
$BuildTools = (Resolve-Path -LiteralPath $BuildTools).Path
$JavaHome = (Resolve-Path -LiteralPath $JavaHome).Path
$Keystore = (Resolve-Path -LiteralPath $Keystore).Path
if (![IO.Path]::IsPathRooted($Output)) {
    $Output = Join-Path $sourceRoot $Output
}
$Output = [IO.Path]::GetFullPath($Output)
[IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($Output)) | Out-Null

function Invoke-Checked([string] $Tool, [string[]] $Arguments) {
    & $Tool @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build step failed ($LASTEXITCODE): $Tool" }
}

$buildDir = Join-Path $sourceRoot ('.dailywake-build-' + [Guid]::NewGuid().ToString('N'))
$savedJavaHome = $env:JAVA_HOME
$env:JAVA_HOME = $JavaHome
try {
    $classes = Join-Path $buildDir 'classes'
    $testClasses = Join-Path $buildDir 'test-classes'
    $dexDir = Join-Path $buildDir 'dex'
    New-Item -ItemType Directory -Path $classes,$testClasses,$dexDir -Force | Out-Null
    $source = Join-Path $sourceRoot 'app/src/main'
    $javaFiles = @(Get-ChildItem -LiteralPath (Join-Path $source 'java') -Filter '*.java' -Recurse |
        ForEach-Object FullName)

    $javac = Join-Path $JavaHome 'bin/javac.exe'
    Invoke-Checked $javac (@('-encoding','UTF-8','--release','8','-classpath',$AndroidJar,'-d',$classes) + $javaFiles)
    $testFile = Join-Path $sourceRoot 'tests/LogicTest.java'
    Invoke-Checked $javac @('-encoding','UTF-8','--release','8','-classpath',$classes,'-d',$testClasses,$testFile)
    $testClasspath = $classes + [IO.Path]::PathSeparator + $testClasses
    Invoke-Checked (Join-Path $JavaHome 'bin/java.exe') @('-classpath',$testClasspath,'org.dailywake.android.LogicTest')

    $compiledJar = Join-Path $buildDir 'app.jar'
    Invoke-Checked (Join-Path $JavaHome 'bin/jar.exe') @('cf',$compiledJar,'-C',$classes,'.')
    $javaExe = Join-Path $JavaHome 'bin/java.exe'
    $d8Jar = Join-Path $BuildTools 'lib/d8.jar'
    Invoke-Checked $javaExe @('-cp',$d8Jar,'com.android.tools.r8.D8','--release','--min-api','26',
        '--lib',$AndroidJar,'--output',$dexDir,$compiledJar)

    $resources = Join-Path $buildDir 'resources.zip'
    $unsignedApk = Join-Path $buildDir 'unsigned.apk'
    $alignedApk = Join-Path $buildDir 'aligned.apk'
    $aapt2 = Join-Path $BuildTools 'aapt2.exe'
    Invoke-Checked $aapt2 @('compile','--dir',(Join-Path $source 'res'),'-o',$resources)
    Invoke-Checked $aapt2 @('link','-I',$AndroidJar,'--manifest',(Join-Path $source 'AndroidManifest.xml'),
        '-o',$unsignedApk,$resources)

    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [IO.Compression.ZipFile]::Open($unsignedApk, [IO.Compression.ZipArchiveMode]::Update)
    try {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $archive, (Join-Path $dexDir 'classes.dex'), 'classes.dex', [IO.Compression.CompressionLevel]::Optimal
        ) | Out-Null
    } finally {
        $archive.Dispose()
    }

    $zipalign = Join-Path $BuildTools 'zipalign.exe'
    Invoke-Checked $zipalign @('-f','4',$unsignedApk,$alignedApk)
    $apksigner = Join-Path $BuildTools 'lib/apksigner.jar'
    $signArguments = @('-jar',$apksigner,'sign','--ks',$Keystore,'--ks-key-alias',$KeyAlias,
        '--v4-signing-enabled','false','--out',$Output)
    if ($env:DAILYWAKE_KEYSTORE_PASSWORD) {
        $signArguments += @('--ks-pass','env:DAILYWAKE_KEYSTORE_PASSWORD')
    }
    Invoke-Checked $javaExe ($signArguments + @($alignedApk))
    Invoke-Checked $javaExe @('-jar',$apksigner,'verify','--verbose',$Output)
    Invoke-Checked $zipalign @('-c','4',$Output)
    Write-Output $Output
} finally {
    $env:JAVA_HOME = $savedJavaHome
    if (Test-Path -LiteralPath $buildDir -PathType Container) {
        $resolvedBuild = (Resolve-Path -LiteralPath $buildDir).Path
        $isChild = [IO.Path]::GetDirectoryName($resolvedBuild) -eq $sourceRoot
        if ($isChild -and [IO.Path]::GetFileName($resolvedBuild) -like '.dailywake-build-*') {
            Remove-Item -LiteralPath $resolvedBuild -Recurse -Force
        }
    }
}
