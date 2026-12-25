#!/usr/bin/env perl
# 나니 하드코어 런처용 distribution.json 만들기.
# 사용: perl tools/build_distro.pl   (C:\dnh 의 새 모드·연출을 가져온 뒤 크기와 MD5 를 잰다. cache 는 올리지 않음)
use strict; use warnings; no utf8;
use Encode (); use JSON::PP; use Digest::MD5; use File::Basename; use Cwd 'abs_path'; use File::Glob 'bsd_glob'; use File::Copy; use File::Path qw(make_path remove_tree);
my $ROOT = dirname(dirname(abs_path($0)));
my $SRC = $ENV{NANI_SRC} || "/c/dnh";
if (-d $SRC) {
    if (my ($j) = sort { -M $a <=> -M $b } bsd_glob("$SRC/배포/nanihard-*.jar")) { unlink bsd_glob("$ROOT/mods/nanihard-*.jar"); copy($j, "$ROOT/mods/".basename($j)) or die $!; }
    my @p = grep { -f "$_/vfx.json" } bsd_glob("$SRC/vfx/제작/out/effects/nani_*");
    if (@p) { my $E = "$ROOT/files/config/portablevfx/effects"; remove_tree($E);
        for my $d (@p) { my $n = basename($d); make_path("$E/$n/textures"); copy("$d/vfx.json","$E/$n/vfx.json") or die $!; for (bsd_glob("$d/textures/*")) { copy($_,"$E/$n/textures/".basename($_)) or die $! } } }
    print "연출 묶음 ".scalar(@p)."개\n";
}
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
           ['org.modrinth:mobends:2.0.0-alpha.4@jar','Mo\' Bends','cache/mobends-2.0.0-alpha.4-26.3-fabric.jar',$R.'F79X5y1E/versions/T1AOWibr/mobends-2.0.0-alpha.4%2B26.3-fabric.jar']) {
    push @mods, { id=>$m->[0], name=>$m->[1], type=>'FabricMod', required=>{value=>JSON::PP::true}, artifact=>art($m->[2],$m->[3]) };
}
# 전용 모드 (mods/ 에서 가장 새 판 하나씩)
for my $m (["dev.portablevfx:portable-vfx-client","PortableVFX","portable-vfx-client-"],["dev.argo:donation-fabric","후원 연결","donation-fabric-"],["com.nani:nanihard","나니 하드코어 화면","nanihard-"]) {
    my @f = sort { -M $a <=> -M $b } bsd_glob("$ROOT/mods/$m->[2]*.jar"); if (!@f) { warn "!! $m->[2]*.jar 이 없습니다\n"; next }
    my $n = basename($f[0]); my ($v) = $n =~ /^\Q$m->[2]\E(.+)\.jar$/;
    push @mods, { id=>"$m->[0]:$v\@jar", name=>Encode::decode_utf8($m->[1]), type=>"FabricMod", required=>{value=>JSON::PP::true}, artifact=>own("mods/$n") };
}
# 연출 묶음 (MD5 있음 = 바뀌면 다시 받음)
for my $f (sort map { bsd_glob("$ROOT/files/config/portablevfx/effects/$_") } "*/vfx.json","*/textures/*") {
    (my $r=$f) =~ s/^\Q$ROOT\E\/files\///; push @mods, { id=>$r, name=>basename($r), type=>"File", artifact=>{ %{own("files/$r")}, path=>$r } };
}
# 쉐이더 (26.3 확인한 판). 처음엔 꺼 둠, K 로 켬
{ my $n='ComplementaryUnbound_r5.10.1.zip'; push @mods, { id=>$n, name=>$n, type=>"File", artifact=>{ %{art("cache/$n",$R.'R6NEzAwj/versions/6R8q1g3h/'.$n)}, path=>"shaderpacks/$n" } }; }
for my $f ("options.txt","servers.dat","config/iris.properties") { push @mods, { id=>$f, name=>$f, type=>"File", artifact=>{ size=>(-s "$ROOT/files/$f")+0, url=>$c->{rawBase}."files/$f", path=>$f } } } # MD5 없음 = 없을 때만 깔림
my $d = { version=>'1.0.0', servers=>[{ id=>$c->{serverId}, name=>$c->{name}, description=>$c->{description}, address=>$c->{address},
    icon=>$c->{rawBase}.'server-icon.png', version=>'1.0.0', minecraftVersion=>'26.3', mainServer=>JSON::PP::true, autoconnect=>JSON::PP::true,
    javaOptions=>{ supported=>'>=25.x', suggestedMajor=>25, ram=>{recommended=>6144,minimum=>4096}, platformOptions=>[{platform=>'win32',architecture=>'x64',distribution=>'CORRETTO',supported=>'>=25.x',suggestedMajor=>25}] },
    modules=>\@mods }] };
open(my $o,'>:raw',"$ROOT/distribution.json") or die $!; print $o $json->encode($d); close $o;
print "ok $c->{address} ".scalar(@mods)."\n";
