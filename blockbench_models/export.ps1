param([switch]$Check)
$ErrorActionPreference='Stop'
$project=Split-Path $PSScriptRoot
$asset=Join-Path $project 'src/main/resources/assets/rivercraft'
$expected=@('bed','chart_table','galley','workbench','chest','rack','journal_table','shelves','lantern','sonar','well','wall_map','captains_chair','deck_bench','ship_wheel','repair_bench','mess_table','galley_counter','cabinet','tackle_rack')
$utf8NoBom=New-Object System.Text.UTF8Encoding($false)

function Convert-JsonObject($obj){
    if($null -eq $obj){return $null}
    if($obj -is [System.Collections.IDictionary]){
        $ht=[ordered]@{}
        foreach($k in $obj.Keys){$ht[$k]=Convert-JsonObject $obj[$k]}
        return $ht
    }
    if($obj -is [System.Management.Automation.PSCustomObject]){
        $ht=[ordered]@{}
        foreach($p in $obj.PSObject.Properties){$ht[$p.Name]=Convert-JsonObject $p.Value}
        return $ht
    }
    if($obj -is [System.Collections.IEnumerable] -and -not ($obj -is [string])){
        $list=[System.Collections.Generic.List[object]]::new()
        foreach($item in $obj){$list.Add((Convert-JsonObject $item))}
        return ,$list.ToArray()
    }
    return $obj
}

function Read-JsonHashtable($path){
    $raw=[IO.File]::ReadAllText($path,$utf8NoBom)
    if($PSVersionTable.PSVersion.Major -ge 7){
        return ($raw | ConvertFrom-Json -AsHashtable -Depth 100)
    }
    return (Convert-JsonObject ($raw | ConvertFrom-Json))
}

function To-Hex($bytes){
    return ([BitConverter]::ToString($bytes) -replace '-','')
}

foreach($name in $expected){
    $source=Join-Path $PSScriptRoot "$name.bbmodel"
    $model=Read-JsonHashtable $source
    if($model.meta.model_format -ne 'free' -or $model.resolution.width -ne 64 -or $model.resolution.height -ne 64 -or $model.textures.Count -ne 1){
        throw "Expected a 64x64 free-format cuboid model with one texture in $source"
    }
    $textureReference=$model.textures[0].source
    if($textureReference -notmatch '^data:image/png;base64,([A-Za-z0-9+/=]+)$'){throw "Missing embedded PNG in $name"}
    $png=[Convert]::FromBase64String($Matches[1])
    if($png.Length -lt 24 -or (To-Hex $png[0..7]) -ne '89504E470D0A1A0A' -or
        (To-Hex $png[16..23]) -ne '0000004000000040'){throw "Invalid PNG dimensions for $name"}
    $sourceTexture=Join-Path $PSScriptRoot "textures/$name.png"
    $destTexture=Join-Path $asset "textures/ship/furniture_$name.png"
    $dest=Join-Path $asset "models/ship/$name.json"
    $elements=@{}
    foreach($element in $model.elements){
        if($element.type -ne 'cube' -or !$element.uuid -or $elements.ContainsKey($element.uuid)){
            throw "Only uniquely identified cuboids are supported in $name"
        }
        $elements.Add($element.uuid,$element)
    }
    if($elements.Count -eq 0 -or $elements.Count -gt 128){throw "Invalid element count in $name"}
    $output=[System.Collections.Generic.List[object]]::new()
    $groups=@{}
    $pivot=@{value=@(8,11.7,0)}
    if($model.Contains('groups') -and $null -ne $model.groups){
        foreach($group in $model.groups){$groups[$group.uuid]=$group}
    }
    function Export-Elements($nodes,$part){
        foreach($node in $nodes){
            if($node -is [System.Collections.IDictionary]){
                $properties=if($groups.ContainsKey($node.uuid)){$groups[$node.uuid]}else{$node}
                if($properties.rotation | Where-Object {$_ -ne 0}){throw "Group rotation is unsupported in $name"}
                $next=if($properties.name -in 'lid','glow','embers'){$properties.name}else{$part}
                if($properties.name -eq 'lid'){
                    if($properties.origin.Count -ne 3 -or ($properties.origin | Where-Object {$_ -lt 0 -or $_ -gt 16})){
                        throw "Lid hinge must be inside 0..16 in $name"
                    }
                    $pivot.value=$properties.origin
                }
                Export-Elements $node.children $next
                continue
            }
            if(!$elements.ContainsKey($node)){throw "Unknown outliner reference in $name"}
            $cube=$elements[$node]
            if($cube.box_uv -or $cube.mirror_uv -or $cube.inflate -or ($cube.rotation | Where-Object {$_ -ne 0})){
                throw "Use face UVs and axis-aligned cuboids in $name ($($cube.name))"
            }
            $faces=[ordered]@{}
            for($axis=0;$axis -lt 3;$axis++){
                if($cube.from.Count -ne 3 -or $cube.to.Count -ne 3 -or $cube.from[$axis] -lt 0 -or
                    $cube.to[$axis] -gt 16 -or $cube.to[$axis] -le $cube.from[$axis]){throw "Cuboid outside 0..16 in $name"}
            }
            foreach($face in 'north','south','west','east','down','up'){
                $data=$cube.faces[$face]
                if($null -eq $data -or $null -eq $data.texture){continue}
                if($data.texture -ne 0 -or $data.rotation -or $data.uv.Count -ne 4 -or
                    ($data.uv | Where-Object {$_ -lt 0 -or $_ -gt 64})){throw "Unsupported face UV in $name"}
                $faces[$face]=$data.uv
            }
            $output.Add([ordered]@{part=$part;from=$cube.from;to=$cube.to;faces=$faces})
        }
    }
    Export-Elements $model.outliner 'base'
    if($output.Count -ne $elements.Count){throw "Every element must appear once in the outliner of $name"}
    $json=ConvertTo-Json -InputObject ([ordered]@{hinge=$pivot.value;cubes=$output.ToArray()}) -Depth 10 -Compress
    if($Check){
        foreach($path in $sourceTexture,$destTexture){
            if([Convert]::ToBase64String([IO.File]::ReadAllBytes($path)) -ne $textureReference.Substring(22)){throw "Out-of-date texture $path"}
        }
        if(([IO.File]::ReadAllText($dest,$utf8NoBom)).TrimEnd() -ne $json){throw "Out-of-date game geometry $dest"}
    }else{
        [IO.File]::WriteAllBytes($sourceTexture,$png)
        [IO.File]::WriteAllBytes($destTexture,$png)
        [IO.File]::WriteAllText($dest,$json,$utf8NoBom)
    }
    Write-Output "$name : $($output.Count) cuboids"
}
