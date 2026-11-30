param(
    [Parameter(Mandatory)] [string] $In,
    # Boxes in image pixels: "x,y,w,h;x,y,w,h"
    [Parameter(Mandatory)] [string] $Rects
)
# Paints solid dark-grey boxes over a PNG, in place: to cover account names, avatars or e-mail
# addresses in a screenshot before it goes into an issue or the docs.
#   tools/qa/paint.ps1 qa-out\zen-hub.png "40,120,300,60"
Add-Type -AssemblyName System.Drawing
$bytes = [System.IO.File]::ReadAllBytes($In)
$ms = New-Object System.IO.MemoryStream(, $bytes)
$src = [System.Drawing.Image]::FromStream($ms)
$bmp = New-Object System.Drawing.Bitmap($src)
$src.Dispose(); $ms.Dispose()
$g = [System.Drawing.Graphics]::FromImage($bmp)
$brush = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 60, 60, 60))
foreach ($r in $Rects.Split(';')) {
    $p = $r.Split(',') | ForEach-Object { [int]$_ }
    $g.FillRectangle($brush, $p[0], $p[1], $p[2], $p[3])
}
$g.Dispose()
$bmp.Save($In, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
"painted $In"
