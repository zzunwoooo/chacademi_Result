#!/usr/bin/env perl
# 나니 다이아서버 런처용 distribution.json 만들기.
# - 기본은 원래 통합런처 배포 정보(tools/base-distribution.json)를 그대로 쓰고
# - 서버 id/이름/주소만 바꾸고, 다이아 서버 UI 모드를 추가하고,
# - options.txt / servers.dat 는 우리 것으로 바꾼다 (MD5 를 비워서 처음 한 번만 깔림 → 유저가 바꾼 설정을 덮어쓰지 않음)
# 사용: perl tools/build_distro.pl   (주소 바꿀 땐 tools/diamond.json 의 address 만 고치고 다시 실행)
use strict; use warnings;
use JSON::PP; use Digest::MD5; use File::Basename; use File::Spec; use Cwd 'abs_path';

my $ROOT = dirname(dirname(abs_path($0)));
my $json = JSON::PP->new->utf8->canonical->pretty;
sub slurp { my $p = shift; open(my $h, '<:raw', $p) or die "$p: $!"; local $/; my $s = <$h>; close $h; return $s; }
sub md5 { my $p = shift; open(my $h, '<:raw', $p) or die "$p: $!"; my $d = Digest::MD5->new->addfile($h)->hexdigest; close $h; return $d; }

my $cfg  = $json->decode(slurp("$ROOT/tools/diamond.json"));
my $base = $json->decode(slurp("$ROOT/tools/base-distribution.json"));
my $RAW  = $cfg->{rawBase};

sub artifact {
    my ($rel, $with_md5) = @_;
    my $p = "$ROOT/$rel";
    my $a = { size => (-s $p) + 0, url => $RAW . $rel };
    $a->{MD5} = md5($p) if $with_md5;
    return $a;
}

# servers.dat (NBT, 압축 없음): 서버 하나 + 리소스팩 자동 허용(acceptTextures=1)
sub nbt_str { my $b = shift; utf8::encode($b) if utf8::is_utf8($b); return pack('n', length($b)) . $b; }
sub write_servers_dat {
    my ($path, $name, $ip) = @_;
    my $entry = "\x08" . nbt_str('name') . nbt_str($name)
              . "\x08" . nbt_str('ip') . nbt_str($ip)
              . "\x01" . nbt_str('acceptTextures') . "\x01"
              . "\x00";
    my $data = "\x0a" . nbt_str('')
             . "\x09" . nbt_str('servers') . "\x0a" . pack('N', 1) . $entry
             . "\x00";
    open(my $h, '>:raw', $path) or die "$path: $!"; print $h $data; close $h;
}
write_servers_dat("$ROOT/files/servers.dat", $cfg->{serverListName}, $cfg->{address});

my $d = $base;
$d->{version} = '1.0.0';
delete $d->{rss}; delete $d->{discord};
my $s = $d->{servers}[0];
$s->{id} = $cfg->{serverId};
$s->{name} = $cfg->{name};
$s->{description} = $cfg->{description};
$s->{address} = $cfg->{address};
delete $s->{discord};
$s->{mainServer} = JSON::PP::true;
$s->{autoconnect} = JSON::PP::true;

my %replace = map { $_ => 1 } ('options.txt', 'servers.dat', 'iris.properties', 'ComplementaryUnbound_r5.5.1.zip.txt');
my @mods = grep { !($_->{type} eq 'File' && $replace{$_->{id}}) } @{ $s->{modules} };

# 서버 UI 모드 (11/29: 다이아 UI 를 빼고 드래곤 하드코어 UI 로 교체)
opendir(my $dh, "$ROOT/mods") or die $!;
for my $fn (sort grep { /\.jar$/ } readdir($dh)) {
    (my $ver = $fn) =~ s/^dragonhc-ui-//; $ver =~ s/\.jar$//;
    push @mods, { id => "com.dragonhc:dragonhc-ui:$ver\@jar", name => "\x{b4dc}\x{b798}\x{acf0} \x{d558}\x{b4dc}\x{cf54}\x{c5b4} UI", type => 'FabricMod',
                  required => { value => JSON::PP::true }, artifact => artifact("mods/$fn", 1) };
}
closedir($dh);

# 플레이어 모션 라이브러리 (강제 댄스 모션 재생에 필요) — 차카데미 런처와 같은 파일
push @mods, { id => 'org.modrinth:playeranimator:2.0.5+1.21.4@jar', name => 'Player Animator', type => 'FabricMod',
              required => { value => JSON::PP::true },
              artifact => { size => 202859, MD5 => '4298800d4a528daa4df8135b1a37721d',
                            url => 'https://cdn.modrinth.com/data/gedNE4y2/versions/ZTeZ33xQ/player-animation-lib-fabric-2.0.5%2B1.21.4.jar' } };

# 설정 파일: MD5 없음 = 없을 때만 깔고, 이미 있으면 유저 설정 유지
for my $pair (['files/options.txt', 'options.txt'], ['files/servers.dat', 'servers.dat'],
              ['files/config/iris.properties', 'config/iris.properties'],
              ['files/shaderpacks/ComplementaryUnbound_r5.5.1.zip.txt', 'shaderpacks/ComplementaryUnbound_r5.5.1.zip.txt']) {
    my ($rel, $path) = @$pair;
    my $a = artifact($rel, 0); $a->{path} = $path;
    push @mods, { id => basename($path), name => basename($path), type => 'File', artifact => $a };
}
# 기본 리소스팩 (오너 11/23: Ginko 판타지 바닐라 GUI). MD5 있음 = 바뀌면 다시 받음. 켜 두는 것은 options.txt(새 설치) / 모드 DefaultSettings 2판(기존 설치)
{
    my $a = artifact('files/resourcepacks/ginko_fantasy_gui.zip', 1); $a->{path} = 'resourcepacks/ginko_fantasy_gui.zip';
    push @mods, { id => 'ginko_fantasy_gui.zip', name => 'Ginko Fantasy GUI', type => 'File', artifact => $a };
}
$s->{modules} = \@mods;
open(my $o, '>:raw', "$ROOT/distribution.json") or die $!; print $o $json->encode($d); close $o;
print "ok $s->{address} ", scalar(@mods), " modules\n";
