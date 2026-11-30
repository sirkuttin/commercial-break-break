param(
    [Parameter(Mandatory)] [string] $Dir,
    [Parameter(Mandatory)] [string] $Out,
    [int] $Cols = 4,
    [int] $W = 480
)
# A contact sheet: every PNG in a folder, in name order, scaled to 16:9 tiles with their names, in
# one image. For looking over a QA run's screenshots at once.
#   tools/qa/sheet.ps1 qa-out qa-out\sheet.png
Add-Type -AssemblyName System.Drawing
$files = Get-ChildItem $Dir -Filter *.png | Where-Object { $_.FullName -ne (Join-Path (Resolve-Path $Dir) (Split-Path $Out -Leaf)) } | Sort-Object Name
$H = [int]($W * 9 / 16)
$rows = [math]::Ceiling($files.Count / $Cols)
$bmp = New-Object System.Drawing.Bitmap ($Cols * $W), ($rows * ($H + 24))
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.Clear([System.Drawing.Color]::Black)
$font = New-Object System.Drawing.Font 'Arial', 12
$i = 0
foreach ($f in $files) {
    try {
        $img = [System.Drawing.Image]::FromFile($f.FullName)
        $x = ($i % $Cols) * $W; $y = [math]::Floor($i / $Cols) * ($H + 24)
        $g.DrawImage($img, $x, $y + 24, $W, $H)
        $img.Dispose()
        $g.DrawString($f.BaseName, $font, [System.Drawing.Brushes]::Yellow, $x + 4, $y + 4)
    } catch { }
    $i++
}
$g.Dispose()
$bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
"sheet $Out"
