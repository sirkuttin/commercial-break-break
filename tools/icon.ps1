param(
    [Parameter(Mandatory)] [string] $Out,
    [string] $Text = '',
    [string] $Fg = '#FFFFFF',
    [int] $Size = 72,
    [switch] $Brand
)
# Draws the foreground of a phone launcher icon (an adaptive icon, 108 dp drawn at 432x432 px) in
# the style of banner.ps1's TV tiles: the service name, with a "CB²" badge below it. The background is
# the service's colour, set in res/mipmap-anydpi/ic_<service>.xml. Launchers crop adaptive icons to
# their own shape, so everything stays inside the central 66 dp (264 px) circle every shape keeps.
# The name shrinks from -Size until it fits.
# Example: tools\icon.ps1 -Out app\src\main\res\drawable-nodpi\icon_tubi.png -Text tubi -Fg "#FFFF13"
# -Brand draws the app's own icon instead (the phone hub, on the app tile's dark background): the
# "CB²" badge alone, large and centred.
#   tools\icon.ps1 -Out app\src\main\res\drawable-nodpi\icon_hub.png -Brand
Add-Type -AssemblyName System.Drawing
$px = 432
$bmp = [System.Drawing.Bitmap]::new($px, $px)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = 'AntiAlias'
$g.TextRenderingHint = 'AntiAliasGridFit'
$g.Clear([System.Drawing.Color]::Transparent)

$center = [System.Drawing.StringFormat]::new()
$center.Alignment = 'Center'
$center.LineAlignment = 'Center'

if ($Brand) {
    # The badge alone: 232x100, its round ends inside the safe circle.
    $badge = [System.Drawing.RectangleF]::new(($px - 232) / 2, ($px - 100) / 2, 232, 100)
    $path = [System.Drawing.Drawing2D.GraphicsPath]::new()
    $r = 50
    $path.AddArc($badge.X, $badge.Y, 2 * $r, 2 * $r, 90, 180)
    $path.AddArc($badge.Right - 2 * $r, $badge.Y, 2 * $r, 2 * $r, 270, 180)
    $path.CloseFigure()
    $g.FillPath([System.Drawing.Brushes]::White, $path)
    $badgeFont = [System.Drawing.Font]::new('Arial', 66, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
    $g.DrawString('CB²', $badgeFont, [System.Drawing.Brushes]::Black, $badge, $center)
    $bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
    $g.Dispose(); $bmp.Dispose()
    "saved $Out (brand)"
    return
}

# The name: as large as fits 236 px across (a little inside the safe circle at its height).
do {
    $nameFont = [System.Drawing.Font]::new('Arial Black', $Size, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
    $width = $g.MeasureString($Text, $nameFont).Width
    if ($width -gt 236) { $Size -= 2 }
} while ($width -gt 236 -and $Size -gt 20)
$nameBrush = [System.Drawing.SolidBrush]::new([System.Drawing.ColorTranslator]::FromHtml($Fg))
$g.DrawString($Text, $nameFont, $nameBrush, [System.Drawing.RectangleF]::new(0, 140, $px, 120), $center)

# Badge: white rounded pill with black "CB²", the TV tiles' badge at twice the size, centred below.
$badge = [System.Drawing.RectangleF]::new(($px - 104) / 2, 270, 104, 42)
$path = [System.Drawing.Drawing2D.GraphicsPath]::new()
$r = 21
$path.AddArc($badge.X, $badge.Y, 2 * $r, 2 * $r, 90, 180)
$path.AddArc($badge.Right - 2 * $r, $badge.Y, 2 * $r, 2 * $r, 270, 180)
$path.CloseFigure()
$g.FillPath([System.Drawing.Brushes]::White, $path)
$badgeFont = [System.Drawing.Font]::new('Arial', 27, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
$g.DrawString('CB²', $badgeFont, [System.Drawing.Brushes]::Black, $badge, $center)

$bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose()
"saved $Out (name at $Size px)"
