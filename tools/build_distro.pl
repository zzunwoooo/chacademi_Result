#!/usr/bin/env perl
# 나니 새해 일출 런처용 distribution.json 만들기.
# - 기본은 원래 통합런처 배포 정보(tools/base-distribution.json)를 그대로 쓰고
# - 서버 id/이름/주소만 바꾸고 필요 없는 미니맵·키 확인 모드·옛 쉐이더를 빼고,
# - options.txt / servers.dat 는 우리 것으로 바꾼다 (MD5 를 비워서 처음 한 번만 깔림 → 유저가 바꾼 설정을 덮어쓰지 않음)
# 사용: perl tools/build_distro.pl   (주소 바꿀 땐 tools/sunrise.json 의 address 만 고치고 다시 실행)
use strict; use warnings;
use JSON::PP; use Digest::MD5; use File::Basename; use File::Spec; use Cwd 'abs_path';

my $ROOT = dirname(dirname(abs_path($0)));
my $json = JSON::PP->new->utf8->canonical->pretty;
sub slurp { my $p = shift; open(my $h, '<:raw', $p) or die "$p: $!"; local $/; my $s = <$h>; close $h; return $s; }
sub md5 { my $p = shift; open(my $h, '<:raw', $p) or die "$p: $!"; my $d = Digest::MD5->new->addfile($h)->hexdigest; close $h; return $d; }

my $cfg  = $json->decode(slurp("$ROOT/tools/sunrise.json"));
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
my @mods = grep { !($_->{type} eq 'File' && $replace{$_->{id}}) && $_->{id} !~ m{^(journeymap:|com\.example\.keyevent|ComplementaryUnbound_)} } @{ $s->{modules} };


# 우리 모드: mods/nani-sunrise-<판>.jar 하나. 크기·MD5 는 여기서 채움.
# 없으면 멈춤. 미리 만들어 볼 때만 --draft (모드 없이 목록을 만듦, 이 상태로 푸시 금지)
my $draft = grep { $_ eq '--draft' } @ARGV;
my @ours = glob("$ROOT/mods/nani-sunrise-*.jar");
die "우리 모드 jar 가 여러 개: @ours\n" if @ours > 1;
die "mods/nani-sunrise-<판>.jar 이 없음 (미리보기는 --draft)\n" if !@ours && !$draft;
opendir(my $dh, "$ROOT/mods") or die $!;
for my $fn (sort grep { /\.jar$/ } readdir($dh)) {
    my ($name, $ver) = $fn =~ /^(.+?)-(\d.*)\.jar$/ or die "이름에 판 번호가 없음: $fn\n";
    push @mods, { id => "com.nanisunrise:$name:$ver\@jar", name => $name, type => 'FabricMod',
                  required => { value => JSON::PP::true }, artifact => artifact("mods/$fn", 1) };
}
closedir($dh);

# 공식 배포처(모드린스)에서 바로 받는 것: tools/modrinth.json (크기·MD5 고정)
for my $m (@{ $json->decode(slurp("$ROOT/tools/modrinth.json")) }) {
    my %a = (size => $m->{size}, MD5 => $m->{md5}, url => $m->{url});
    if ($m->{path}) { $a{path} = $m->{path}; push @mods, { id => basename($m->{path}), name => $m->{name}, type => 'File', artifact => \%a }; }
    else { push @mods, { id => $m->{id}, name => $m->{name}, type => 'FabricMod', required => { value => JSON::PP::true }, artifact => \%a }; }
}

# 설정 파일: MD5 없음 = 없을 때만 깔고, 이미 있으면 유저 설정 유지
# 쉐이더 설정값은 shaderSettingsAlways 가 true 면 MD5 를 넣어 켤 때마다 우리 값으로 맞춤 (값 조정이 바로 퍼지게)
my $sh = 'shaderpacks/ComplementaryUnbound_r5.10.1.zip.txt';
for my $pair (['files/options.txt', 'options.txt', 0], ['files/servers.dat', 'servers.dat', 0],
              ['files/config/iris.properties', 'config/iris.properties', 0],
              ["files/$sh", $sh, $cfg->{shaderSettingsAlways} ? 1 : 0]) {
    my ($rel, $path, $md) = @$pair;
    my $a = artifact($rel, $md); $a->{path} = $path;
    push @mods, { id => basename($path), name => basename($path), type => 'File', artifact => $a };
}
$s->{modules} = \@mods;
open(my $o, '>:raw', "$ROOT/distribution.json") or die $!; print $o $json->encode($d); close $o;
print "ok $s->{address} ", scalar(@mods), " modules\n";
