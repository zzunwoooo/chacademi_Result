#!/usr/bin/env perl
# 꾸한성 도둑들 런처용 distribution.json 만들기.
# - 기본은 원래 통합런처 배포 정보(tools/base-distribution.json)를 그대로 쓰고
# - 서버 id/이름/주소만 바꾸고 필요 없는 미니맵(journeymap)을 빼고,
# - options.txt / servers.dat 는 우리 것으로 바꾼다 (MD5 를 비워서 처음 한 번만 깔림 → 유저가 바꾼 설정을 덮어쓰지 않음)
# 사용: perl tools/build_distro.pl   (주소 바꿀 땐 tools/thieves.json 의 address 만 고치고 다시 실행)
use strict; use warnings;
use JSON::PP; use Digest::MD5; use File::Basename; use File::Spec; use Cwd 'abs_path';

my $ROOT = dirname(dirname(abs_path($0)));
my $json = JSON::PP->new->utf8->canonical->pretty;
sub slurp { my $p = shift; open(my $h, '<:raw', $p) or die "$p: $!"; local $/; my $s = <$h>; close $h; return $s; }
sub md5 { my $p = shift; open(my $h, '<:raw', $p) or die "$p: $!"; my $d = Digest::MD5->new->addfile($h)->hexdigest; close $h; return $d; }

my $cfg  = $json->decode(slurp("$ROOT/tools/thieves.json"));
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
my @mods = grep { !($_->{type} eq 'File' && $replace{$_->{id}}) && $_->{id} !~ /^journeymap:/ } @{ $s->{modules} };


# 최적화 모드 (linring-opt 1.21.4 판). mods/ 에 linring-opt-*.jar 가 있을 때만 목록에 들어감
opendir(my $dh, "$ROOT/mods") or die $!;
for my $fn (sort grep { /^linring-opt-.*\.jar$/ } readdir($dh)) {
    (my $ver = $fn) =~ s/^linring-opt-//; $ver =~ s/\.jar$//;
    my $a = artifact("mods/$fn", 1);
    $a->{url} =~ s/\+/%2B/g;   # 파일 이름의 + 는 주소에서 %2B 로
    push @mods, { id => "kr.chacademi.thieves:linring-opt:$ver\@jar", name => "Linring Opt", type => "FabricMod",
                  required => { value => JSON::PP::true }, artifact => $a };
}
closedir($dh);

# 꾸한성 도둑들 화면 모드 (칠판 쓰기·선택 창, 진행자 단축키). mods/ 에 thieves-ui-*.jar 가 있을 때만
opendir($dh, "$ROOT/mods") or die $!;
for my $fn (sort grep { /^thieves-ui-.*\.jar$/ } readdir($dh)) {
    (my $ver = $fn) =~ s/^thieves-ui-//; $ver =~ s/\.jar$//;
    my $a = artifact("mods/$fn", 1);
    $a->{url} =~ s/\+/%2B/g;
    push @mods, { id => "com.thieves:thieves-ui:$ver\@jar", name => "Thieves UI", type => "FabricMod",
                  required => { value => JSON::PP::true }, artifact => $a };
}
closedir($dh);

# 꾸한성 도둑들 영상 묶음 (게임 안에서 트는 룰 영상의 그림·소리). mods/ 에 thieves-video-*.jar 가 있을 때만
opendir($dh, "$ROOT/mods") or die $!;
for my $fn (sort grep { /^thieves-video-.*\.jar$/ } readdir($dh)) {
    (my $ver = $fn) =~ s/^thieves-video-//; $ver =~ s/\.jar$//;
    my $a = artifact("mods/$fn", 1);
    push @mods, { id => "com.thieves:thieves-video:$ver\@jar", name => "Thieves Video", type => "FabricMod",
                  required => { value => JSON::PP::true }, artifact => $a };
}
closedir($dh);

# 말할 때 머리 커지기 (Talking Heads, 플라스모 보이스 애드온). mods/ 에 talking-heads-*.jar 가 있을 때만
opendir($dh, "$ROOT/mods") or die $!;
for my $fn (sort grep { /^talking-heads-.*\.jar$/ } readdir($dh)) {
    (my $ver = $fn) =~ s/^talking-heads-//; $ver =~ s/\.jar$//;
    my $a = artifact("mods/$fn", 1);
    $a->{url} =~ s/\+/%2B/g;
    push @mods, { id => "me.zipestudio:talkingheads:$ver\@jar", name => "Talking Heads", type => "FabricMod",
                  required => { value => JSON::PP::true }, artifact => $a };
}
closedir($dh);

# 설정 파일: MD5 없음 = 없을 때만 깔고, 이미 있으면 유저 설정 유지
for my $pair (['files/options.txt', 'options.txt'], ['files/servers.dat', 'servers.dat'],
              ['files/config/iris.properties', 'config/iris.properties'],
              ['files/shaderpacks/ComplementaryUnbound_r5.5.1.zip.txt', 'shaderpacks/ComplementaryUnbound_r5.5.1.zip.txt']) {
    my ($rel, $path) = @$pair;
    my $a = artifact($rel, 0); $a->{path} = $path;
    push @mods, { id => basename($path), name => basename($path), type => 'File', artifact => $a };
}
$s->{modules} = \@mods;
open(my $o, '>:raw', "$ROOT/distribution.json") or die $!; print $o $json->encode($d); close $o;
print "ok $s->{address} ", scalar(@mods), " modules\n";
