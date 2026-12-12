param([string]$Project = (Resolve-Path (Join-Path $PSScriptRoot '../../..' )).Path)
Add-Type -AssemblyName System.Drawing
$assets=Join-Path $Project 'src/main/resources/assets/rivercraft'
$lang=Get-Content -LiteralPath (Join-Path $assets 'lang/ru_ru.json') -Encoding utf8 -Raw | ConvertFrom-Json -AsHashtable
$textures=@{}
foreach($name in @('oak','leather','paper','bronze','compass','chart','icons')){
    $textures[$name]=[Drawing.Bitmap]::new((Join-Path $assets "textures/gui/journal/$name.png"))
}
function C([int]$hex){[Drawing.Color]::FromArgb(255,($hex -shr 16) -band 255,($hex -shr 8) -band 255,$hex -band 255)}
function Fill($x,$y,$w,$h,$hex,[int]$alpha=255){
    $brush=[Drawing.SolidBrush]::new([Drawing.Color]::FromArgb($alpha,(C $hex)))
    try{$g.FillRectangle($brush,$x,$y,$w,$h)}finally{$brush.Dispose()}
}
function Tex($asset,$x,$y,$w,$h){$g.DrawImage($textures[$asset],[Drawing.Rectangle]::new($x,$y,$w,$h))}
function Icon($id,$x,$y){$g.DrawImage($textures.icons,[Drawing.Rectangle]::new($x,$y,20,20),[Drawing.Rectangle]::new($id*10,0,10,10),[Drawing.GraphicsUnit]::Pixel)}
function TextAt($str,$x,$y,$w,$sz,$hex,[bool]$bold=$false){
    $style=if($bold){[Drawing.FontStyle]::Bold}else{[Drawing.FontStyle]::Regular}
    $f=[Drawing.Font]::new('Cascadia Mono',$sz,$style,[Drawing.GraphicsUnit]::Pixel)
    $brush=[Drawing.SolidBrush]::new((C $hex))
    $fmt=[Drawing.StringFormat]::GenericTypographic
    try{$g.DrawString($str,$f,$brush,[Drawing.RectangleF]::new($x,$y,$w,500),$fmt)}
    finally{$fmt.Dispose();$brush.Dispose();$f.Dispose()}
}
function Q($suffix){$lang['campaign.rivercraft.'+$suffix]}
function A($suffix){Q ('adventure.'+$suffix)}
function Row($icon,$label,$y,$color,[bool]$selected=$false){
    if($selected){Fill 67 $y 416 37 0x294848; Fill 67 $y 2 37 0x8fd8ca}
    Icon $icon 77 ($y+7)
    TextAt $label 107 ($y+9) 365 16 $color
}
$gold=0xe6bc76; $cream=0xeee0bc; $teal=0x8fd8ca; $ink=0x261812; $green=0x214644
foreach($mode in @('all','active','complete','history','intro')){
    $bmp=[Drawing.Bitmap]::new(1276,850)
    $g=[Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode=[Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    $g.PixelOffsetMode=[Drawing.Drawing2D.PixelOffsetMode]::Half
    $g.TextRenderingHint=[Drawing.Text.TextRenderingHint]::SingleBitPerPixelGridFit
    Fill 0 0 1276 850 0x101a1e
    Fill 43 32 1190 780 0xb99058
    Tex 'oak' 45 34 1186 776
    Tex 'compass' 64 48 57 57
    TextAt (A 'title') 140 51 840 23 $gold $true
    $subtitle=if($mode -eq 'intro'){A 'subtitle'}else{(A 'progress').Replace('%s из %s','4 из 30')}
    TextAt $subtitle 140 82 850 17 0xb4bcb3
    TextAt '×' 1183 54 24 21 $cream
    Tex 'bronze' 62 109 1152 4
    if($mode -eq 'intro'){
        Tex 'leather' 69 130 1137 650
        Tex 'chart' 102 269 365 365
        TextAt (A 'intro.title') 510 336 609 26 $gold $true
        TextAt ((A 'intro.text').Replace('%s','J')) 510 390 583 22 $cream
    }else{
        $tabNames=@('all','active','complete','history')
        $x=69
        foreach($tab in $tabNames){
            $active=$tab -eq $mode; $colour=if($active){0x315354}else{0x131e21}
            Fill $x 121 282 30 $colour
            if($active){Fill $x 149 282 2 $teal}
            TextAt (A ('tab.'+$tab)) ($x+22) 127 258 17 $(if($active){$teal}else{$cream}) $true
            $x+=285
        }
        Tex 'leather' 63 160 429 619
        Tex 'paper' 505 160 704 619
        Fill 521 170 672 601 0xefd4a0 185
        $y=171
        switch($mode){
            'all' {
                foreach($row in @(@(0,'I · Бутылка из океана',3),@(3,(Q 'q01a.title')), @(3,(Q 'q01b.title')),@(3,(Q 'q01c.title')),@(0,'II · Огни маяка',1),@(3,(Q 'q02a.title')),@(2,(Q 'q02b.title')),@(4,'Закрытое задание 3'),@(4,'Глава 3 закрыта',0),@(4,'Закрытое задание 1'),@(4,'Закрытое задание 2'),@(4,'Закрытое задание 3'),@(4,'Глава 4 закрыта',0))){
                    Row $row[0] $row[1] $y $(if($row[0] -eq 4){0xb4bcb3}elseif($row[0] -eq 0){$gold}else{$teal}) ($row[0] -eq 2)
                    if($row.Count -eq 3){Fill 449 ($y+10) 28 4 0x473f34; Fill 449 ($y+10) ($row[2]*9) 4 $teal; TextAt ($row[2].ToString()+'/3') 449 ($y+16) 38 13 $cream}
                    $y+=40
                }
            }
            'active' {Row 0 'II · Огни маяка' $y $gold; Row 2 (Q 'q02b.title') ($y+40) $teal $true}
            'complete' {
                foreach($row in @(@(0,'I · Бутылка из океана'),@(3,(Q 'q01a.title')),@(3,(Q 'q01b.title')),@(3,(Q 'q01c.title')),@(0,'II · Огни маяка'),@(3,(Q 'q02a.title')))){
                    Row $row[0] $row[1] $y $(if($row[0] -eq 0){$gold}else{$teal}) ($row[1] -eq (Q 'q02a.title'));$y+=40
                }
            }
            'history' {
                foreach($row in @(@(0,(A 'history.completed')),@(3,(Q 'q02a.title')),@(3,(Q 'q01c.title')),@(3,(Q 'q01b.title')),@(3,(Q 'q01a.title')),@(5,(A 'history.dialogs')),@(5,(A 'history.dialog.L01')),@(5,(A 'history.dialog.D01')),@(6,(A 'history.letters')),@(6,'L01 · Герметичная бутылка'),@(7,(A 'history.places')),@(7,(Q 'city.0')),@(7,(Q 'city.1')))){
                    Row $row[0] $row[1] $y $(if($row[0] -eq 0){$gold}else{$cream}) ($row[1] -eq (A 'history.dialog.D01'));$y+=40
                }
            }
        }
        if($mode -eq 'history'){
            TextAt (A 'history.dialog.D01') 543 193 627 22 $green $true
            TextAt ((Q 'dialog.D01') -replace '^.*?\n\n','') 543 236 623 18 $ink
        }else{
            $quest=if($mode -eq 'complete'){'q02a'}else{'q02b'}
            TextAt (Q "$quest.title") 543 192 627 22 $ink $true
            TextAt (Q "$quest.description") 543 238 627 18 0x493021
            TextAt (A 'goals') 543 322 627 17 $green $true
            TextAt (Q "$quest.objective") 543 351 627 18 $ink
            $where=if($mode -eq 'complete'){Q 'city.0'}else{Q 'city.1'}
            TextAt ("Место назначения  ·  "+$where+'  ·  X 256, Z 0') 543 448 627 17 $ink
            $current=[int]($mode -eq 'complete')
            TextAt ((A 'count').Replace('%s / %s',"$current / 1")) 543 492 620 17 $green
            Fill 543 521 324 8 0x9e7952
            if($current){Fill 543 521 324 8 0x34736a;Icon 8 543 550;TextAt 'Награда  ·  Изумруд ×2' 575 550 600 18 $green}
            else{Fill 541 724 630 34 0x253d3a;TextAt (A 'untrack') 715 732 430 17 $cream}
        }
    }
    $g.Dispose()
    $bmp.Save((Join-Path $PSScriptRoot "$mode.png"),[Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}
foreach($texture in $textures.Values){$texture.Dispose()}