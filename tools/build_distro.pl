#!/usr/bin/env perl
# 말왕 제3회 건축 콘테스트 시상자 런처용 distribution.json 만들기.
# 사용: perl tools/build_distro.pl   (cache/ 에 받아 둔 모드·Fabric 파일로 크기와 MD5 를 잰다. cache 는 올리지 않음)
use strict; use warnings; use utf8;
use JSON::PP; use Digest::MD5; use File::Basename; use Cwd 'abs_path';
my $ROOT = dirname(dirname(abs_path($0)));
sub slurp { open(my $h,'<:raw',$_[0]) or die "$_[0]: $!"; local $/; <$h> }
sub md5 { Digest::MD5::md5_hex(slurp($_[0])) }
my $json = JSON::PP->new->utf8->canonical->pretty;
my $c = $json->decode(slurp("$ROOT/tools/server.json"));
sub art { my ($file,$url)=@_; return { size => (-s "$ROOT/$file")+0, MD5 => md5("$ROOT/$file"), url => $url } }
sub own { my $f=shift; return art($f, $c->{rawBase}.$f) }
my $M='https://maven.fabricmc.net/';
my @sub = ({ id=>'fabric-loader-0.20.1-26.3', name=>'Fabric (version.json)', type=>'VersionManifest', artifact=>own('fabric/fabric-loader-0.20.1-26.3.json') });
for my $l (['org.ow2.asm','asm','9.10.1'],['org.ow2.asm','asm-analysis','9.10.1'],['org.ow2.asm','asm-commons','9.10.1'],['org.ow2.asm','asm-tree','9.10.1'],['org.ow2.asm','asm-util','9.10.1'],['net.fabricmc','sponge-mixin','0.17.5+mixin.0.8.7']) {
    my ($g,$a,$v)=@$l; (my $p=$g)=~tr|.|/|;
    push @sub, { id=>"$g:$a:$v", name=>"Fabric ($a)", type=>'Library', artifact=>art("cache/$a-$v.jar","$M$p/$a/$v/$a-$v.jar") };
}
my @mods = ({ id=>'net.fabricmc:fabric-loader:0.20.1', name=>'Fabric (fabric-loader)', type=>'Fabric', subModules=>\@sub,
    artifact=>art('cache/fabric-loader-0.20.1.jar',$M.'net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar') });
my $R='https://cdn.modrinth.com/data/';
for my $m (['org.modrinth:fabric-api:0.169.0@jar','Fabric API','cache/fabric-api-0.169.0-26.3.jar',$R.'P7dR8mSH/versions/nhe4QKNC/fabric-api-0.169.0%2B26.3.jar'],
           ['org.modrinth:sodium:0.9.4@jar','Sodium','cache/sodium-fabric-0.9.4-mc26.3.jar',$R.'AANobbMI/versions/WpLMZKBh/sodium-fabric-0.9.4%2Bmc26.3.jar'],
           ['org.modrinth:iris:1.12.3@jar','Iris','cache/iris-fabric-1.12.3-mc26.3.jar',$R.'YL57xq9U/versions/fvZhQOqk/iris-fabric-1.12.3%2Bmc26.3.jar'],
           ['org.modrinth:bobby:5.2.16@jar','Bobby','cache/bobby-5.2.16-mc26.3.jar',$R.'M08ruV16/versions/J7YnfCss/bobby-5.2.16%2Bmc26.3.jar'],
           ['org.modrinth:fabric-language-kotlin:1.14.4@jar','Fabric Language Kotlin','cache/fabric-language-kotlin-1.14.4-kotlin.2.5.0.jar',$R.'Ha28R6CL/versions/5gm6MHc3/fabric-language-kotlin-1.14.4%2Bkotlin.2.5.0.jar'],
           ['org.modrinth:no-fog-perfected:1.1.1@jar','No Fog Perfected','cache/no-fog-perfected-26.3-fabric-1.1.1.jar',$R.'KtwO5TWA/versions/xahR8GQO/no-fog-perfected-26.3-fabric-1.1.1.jar'],
           ['org.modrinth:flashback:0.50.0@jar','Flashback','cache/Flashback-0.50.0-for-MC26.3.jar',$R.'4das1Fjq/versions/U1mfuj15/Flashback-0.50.0-for-MC26.3.jar']) {
    my $opt = $m->[0] =~ /no-fog-perfected/;   # 12/13 오너: 런처에서 켜고 끌 수 있게 (기본 켜짐)
    push @mods, { id=>$m->[0], name=>$m->[1], type=>'FabricMod', required=>($opt ? {value=>JSON::PP::false, def=>JSON::PP::true} : {value=>JSON::PP::true}), artifact=>art($m->[2],$m->[3]) };
}
my ($bm) = map { basename($_) } glob("$ROOT/mods/build-mini-*.jar"); my ($bv) = $bm =~ /build-mini-(.+)\.jar/;
push @mods, { id=>"com.geoncon:build-mini:$bv\@jar", name=>'건축 콘테스트', type=>'FabricMod', required=>{value=>JSON::PP::true}, artifact=>own("mods/$bm") };
my ($jm) = map { basename($_) } glob("$ROOT/mods/geoncon-judge-*.jar"); my ($jv) = $jm =~ /geoncon-judge-(.+)\.jar/;
push @mods, { id=>"com.geoncon:geoncon-judge:$jv\@jar", name=>'시상자 화면', type=>'FabricMod', required=>{value=>JSON::PP::true}, artifact=>own("mods/$jm") };
for my $f ("options.txt","servers.dat") { push @mods, { id=>$f, name=>$f, type=>"File", artifact=>{ size=>(-s "$ROOT/files/$f")+0, url=>$c->{rawBase}."files/$f", path=>$f } } } # MD5 없음 = 없을 때만 깔림
# Bobby 렌더 거리 상한 (MD5 있음 = 이미 설치한 사람도 맞춰 줌)
push @mods, { id=>"config/bobby.conf", name=>"bobby.conf", type=>"File", artifact=>{ size=>(-s "$ROOT/files/config/bobby.conf")+0, MD5=>md5("$ROOT/files/config/bobby.conf"), url=>$c->{rawBase}."files/config/bobby.conf", path=>"config/bobby.conf" } };
# 작품별 쉐이더·설정·리소스팩 (MD5 있음 = 켤 때마다 원래 값으로 맞춰 줌). 어느 작품에 무엇을 켤지는 files/config/geonconjudge_looks.properties
for my $p (map { substr($_, length("$ROOT/files/")) } sort glob("$ROOT/files/shaderpacks/* $ROOT/files/resourcepacks/* $ROOT/files/config/geonconjudge_looks.properties")) {
    push @mods, { id=>$p, name=>basename($p), type=>"File", artifact=>{ %{own("files/$p")}, path=>$p } };
}
my $d = { version=>'1.0.0', servers=>[{ id=>$c->{serverId}, name=>$c->{name}, description=>$c->{description}, address=>$c->{address},
    icon=>$c->{rawBase}.'server-icon.png', version=>'1.0.0', minecraftVersion=>'26.3', mainServer=>JSON::PP::true, autoconnect=>JSON::PP::true,
    javaOptions=>{ supported=>'>=25.x', suggestedMajor=>25, ram=>{recommended=>6144,minimum=>4096}, platformOptions=>[{platform=>'win32',architecture=>'x64',distribution=>'TEMURIN',supported=>'>=25.x',suggestedMajor=>25}] },
    modules=>\@mods }] };
open(my $o,'>:raw',"$ROOT/distribution.json") or die $!; print $o $json->encode($d); close $o;
print "ok $c->{address} ".scalar(@mods)."\n";
