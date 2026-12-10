# 무인도 캠핑 "현실 모드" 시험 서버(1.21.1 Fabric, Conquest Reforged) 항목을 만들어 distribution.json 에 두 번째 서버로 붙인다.
# build_distro.pl 이 끝에서 do 로 부른다. 모드는 원래 배포 주소(Modrinth)에서 그대로 받게 한다(다시 올리지 않음).
# 주의: 이 파일 변수는 전부 my. 받은 파일은 tools/.cache 에 쌓아 값만 잰다.
use strict; use warnings; use utf8; use JSON::PP; use Digest::MD5; use Digest::SHA; use File::Path 'make_path';
our ($RAW_R, $JAVA_R);
my $C = 'tools/.cache'; make_path($C);
sub r_sums { my ($f) = @_; open my $h, '<:raw', $f or die "$f: $!"; my $m = Digest::MD5->new->addfile($h)->hexdigest; close $h;
    return (MD5 => $m, SHA256 => Digest::SHA->new(256)->addfile($f, 'b')->hexdigest, size => -s $f); }
sub r_get { my ($url) = @_; my ($n) = $url =~ m{([^/]+)$}; my $f = "$C/$n";
    unless (-s $f) { system('curl', '-sfL', '--retry', '3', '-o', $f, $url) == 0 or die "받기 실패: $url\n"; } return $f; }
my $M = 'https://cdn.modrinth.com/data';
my @MODS = (   # 이름, 버전, 주소 — Conquest 공식 모드팩 1.7.0 구성 + 소리 모드
  ['conquest-reforged','1.7.0',"$M/s93iojuG/versions/WdpT5thD/ConquestReforged-fabric-1.21.1-1.7.0.jar"],
  ['animatica','0.6.1',"$M/PRN43VSY/versions/LHBm6fEV/animatica-0.6.1%2B1.21.jar"],
  ['ardagrass','1.3.3',"$M/90wM2vXN/versions/h9edmsZu/ArdaGrass-1.3.3-1.21.1.jar"],
  ['azurelib','3.1.11',"$M/7zlUOZvb/versions/9iKX3SwF/azurelib-fabric-1.21.1-3.1.11.jar"],
  ['cloth-config','15.0.140',"$M/9s6osm5g/versions/HpMb5wGb/cloth-config-15.0.140-fabric.jar"],
  ['entity-model-features','3.2.4',"$M/4I1XuqiY/versions/NLDNY8vg/entity_model_features-3.2.4-1.21-fabric.jar"],
  ['entity-texture-features','7.1',"$M/BVzZfTc1/versions/udcdeUXw/entity_texture_features_1.21-fabric-7.1.jar"],
  ['entityculling','1.10.3',"$M/NNAgCjsB/versions/WQdwjoRP/entityculling-fabric-1.10.3-mc1.21.1.jar"],
  ['fabric-api','0.116.12',"$M/P7dR8mSH/versions/Lwt6YYHL/fabric-api-0.116.12%2B1.21.1.jar"],
  ['ferritecore','7.0.3',"$M/uXXizFIs/versions/sOzRw3CG/ferritecore-7.0.3-fabric.jar"],
  ['immediatelyfast','1.6.10',"$M/5ZwdcRci/versions/yHztKxR5/ImmediatelyFast-Fabric-1.6.10%2B1.21.1.jar"],
  ['iris','1.8.8',"$M/YL57xq9U/versions/zsoi0dso/iris-fabric-1.8.8%2Bmc1.21.1.jar"],
  ['lithium','0.15.3',"$M/gvQqBUqZ/versions/XQJtuOTA/lithium-fabric-0.15.3%2Bmc1.21.1.jar"],
  ['medievalarmscr','2.1.0',"$M/fYcVkuT5/versions/FqQjwWmZ/MedievalArmsCR-fabric-2.1.0.jar"],
  ['midnightlib','1.9.3',"$M/codAaoxh/versions/as2ZKoB1/midnightlib-fabric-1.9.3%2B1.21.1.jar"],
  ['modmenu','11.0.4',"$M/mOgUt4GM/versions/v6Xx3fbU/modmenu-11.0.4.jar"],
  ['placeholder-api','2.4.2',"$M/eXts2L7r/versions/U5bhVym2/placeholder-api-2.4.2%2B1.21.jar"],
  ['polytone','3.5.5',"$M/3qAYkBMB/versions/jeNTdDVS/polytone-1.21-3.5.5-fabric.jar"],
  ['puzzle','2.3.0',"$M/3IuO68q1/versions/DuV4z8Sp/puzzle-fabric-2.3.0%2B1.21.1.jar"],
  ['reeses-sodium-options','1.8.3',"$M/Bh37bMuy/versions/KoUrx3jJ/reeses-sodium-options-fabric-1.8.3%2Bmc1.21.4.jar"],
  ['sodium','0.6.13',"$M/AANobbMI/versions/u1OEbNKx/sodium-fabric-0.6.13%2Bmc1.21.1.jar"],
  ['westeros-continuity','3.0.6',"$M/djj6SN9J/versions/NA53TDsd/westeros-continuity-3.0.6%2B1.21.jar"],
  ['yacl','3.8.2',"$M/1eAoo2KR/versions/o3cDn8Vp/yet_another_config_lib_v3-3.8.2%2B1.21.1-fabric.jar"],
  ['plasmovoice','2.2.0',"$M/1bZhdhsH/versions/QNs5Yt0q/plasmovoice-fabric-1.21.1-2.2.0.jar"],
  ['sound-physics-remastered','1.5.5',"$M/qyVF9oeo/versions/6O6AtcYQ/sound-physics-remastered-fabric-1.21.1-1.5.5.jar"],
  ['pv-addon-soundphysics','1.1.2',"$M/K1y8brkJ/versions/kmyhU2jp/pv-addon-soundphysics-1.1.2.jar"],
  ['ambientsounds','6.3.11',"$M/fM515JnW/versions/54u7eI2t/AmbientSounds_FABRIC_v6.3.11_mc1.21.1.jar"],
  ['creativecore','2.13.54',"$M/OsZiaDHq/versions/Ise84NW9/CreativeCore_FABRIC_v2.13.54_mc1.21.1.jar"],
  ['presence-footsteps','1.11.2',"$M/rcTfTZr3/versions/CrvsDgLW/PresenceFootsteps-1.11.2%2B1.21.jar"],
  ['no-chat-reports','2.9.1',"$M/qQyHxfxd/versions/D8K0KJXM/NoChatReports-FABRIC-1.21.1-v2.9.1.jar"],
  ['blurserveraddress','1.2.0',"$M/559boQnq/versions/B3hnPPlR/blurserveraddress-fabric-1.2.0%2Bmc1.21.1.jar"],
);
my @mods;
{   # Fabric 0.19.3 (버전 파일은 고정본)
    my $pf = 'realism/fabric-loader-0.19.3-1.21.1.json'; open my $h, '<', $pf or die $!; local $/; my $p = decode_json(<$h>); close $h;
    my (@sub, $main);
    push @sub, { id => 'fabric-loader-0.19.3-1.21.1', name => 'Official Fabric profile', type => 'VersionManifest', artifact => { r_sums($pf), url => "$RAW_R/$pf" } };
    for my $l (@{ $p->{libraries} }) {
        my ($g, $a, $v) = split /:/, $l->{name}; (my $gp = $g) =~ tr{.}{/};
        my $u = "https://maven.fabricmc.net/$gp/$a/$v/$a-$v.jar"; my $e = { id => $l->{name}, name => $a, artifact => { r_sums(r_get($u)), url => $u } };
        if ($a eq 'fabric-loader') { $main = $e } else { push @sub, { %$e, type => 'Library' } }
    }
    push @mods, { %$main, name => 'Fabric Loader', type => 'Fabric', subModules => \@sub };
}
push @mods, map { my ($n, $v, $u) = @$_; { id => "kr.camp.realism:$n:$v\@jar", name => $n, type => 'FabricMod', artifact => { r_sums(r_get($u)), url => $u } } } @MODS;
# 우리가 만든 현실 모드 전용 모드 (realism/mods/이름-버전.jar)
for my $jar (sort glob('realism/mods/*.jar')) {
    my ($art, $ver) = $jar =~ m{realism/mods/(.+)-([\d.]+)\.jar$} or die "이름-버전.jar 아님: $jar\n";
    push @mods, { id => "kr.camp.realism:$art:$ver\@jar", name => $art, type => 'FabricMod', artifact => { r_sums($jar), url => "$RAW_R/$jar" } };
}
my $bl = "$M/ZvMtQlho/versions/kC2Y8q1P/Bliss_v2.1.2_%28Chocapic13_Shaders_edit%29.zip";
push @mods, { id => 'shaderpacks/Bliss_v2.1.2.zip', name => 'Bliss', type => 'File', artifact => { r_sums(r_get($bl)), path => 'shaderpacks/Bliss_v2.1.2.zip', url => $bl } };
for my $f (sort grep { -f } map { glob("realism/files/$_") } qw(* */* */*/* */*/*/*)) {
    (my $rel = $f) =~ s{^realism/files/}{};
    push @mods, { id => $rel, name => $rel, type => 'File',
        ($rel eq 'servers.dat' ? () : (updatePolicy => $rel =~ /client-defaults/ ? 'managed' : 'seed')),
        ($rel eq 'options.txt' ? (seedVersion => '20261210a') : ()),
        artifact => { r_sums($f), path => $rel, url => "$RAW_R/$f" } };
}
return { id => 'camp-realism-1.21.1', name => '무인도 캠핑 (현실 모드 시험)', description => 'Minecraft 1.21.1 (Fabric) Conquest Reforged',
    icon => "$RAW_R/server-icon.png", version => '1.0.0', address => '211.53.196.231:25870', minecraftVersion => '1.21.1',
    mainServer => JSON::PP::false, autoconnect => JSON::PP::true, javaOptions => $JAVA_R, modules => \@mods };
