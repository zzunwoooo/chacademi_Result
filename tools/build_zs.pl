#!/usr/bin/perl
# 다비 좀비 서바이벌(ZSurvival) 런처 배포 목록(distribution.json) 만들기.  perl tools/build_zs.pl
# 바탕 = tools/base-siren.json (사이렌 런처 1.21.11 목록 사본). 거기서 Fabric·Fabric API·Sodium·Iris·한글 패치·Continuity·쉐이더와 그 설정만 그대로 가져오고
# (주소는 원래 배포 주소 그대로), 이 브랜치의 mods/*.jar 와 files/ 를 더한다.
# files/ 의 파일은 이름 끝에 내용 해시를 붙인 사본을 만들어 가리킨다 (raw 주소가 몇 분 동안 옛 내용을 주는 것을 피함).
use strict; use warnings;
use JSON::PP; use Digest::MD5; use Digest::SHA; use File::Copy;

my $RAW = 'https://raw.githubusercontent.com/zzunwoooo/chacademi_Result/refs/heads/claude/zomboid-launcher-distro';
my $ADDRESS = '211.53.196.235:25870';   # 저쪽 촬영 서버, 자동 접속
my $NAME = '다비 좀비 서바이벌';

open my $fh, '<:raw', 'tools/base-siren.json' or die $!; local $/; my $base = decode_json(<$fh>); close $fh;
my $from = $base->{servers}[0];

my @KEEP_MODS  = qw(fabric-api sodium iris koreanpatch continuity);
my @KEEP_FILES = ('shaderpacks/ComplementaryUnbound_r5.5.1.zip', 'config/iris.properties', 'config/iris-excluded.json',
                  'config/sodium-options.json', 'config/sodium-mixins.properties', 'config/koreanpatch.json5');
my %keepFile = map { $_ => 1 } @KEEP_FILES;

sub sums {
    my ($file) = @_;
    open my $f, '<:raw', $file or die "$file: $!";
    my $md5 = Digest::MD5->new->addfile($f)->hexdigest; close $f;
    open $f, '<:raw', $file or die; my $sha = Digest::SHA->new(256)->addfile($f)->hexdigest; close $f;
    return (MD5 => $md5, SHA256 => $sha, size => -s $file);
}

my (@mods, @files, %seen);
for my $m (@{ $from->{modules} }) {
    if ($m->{type} eq 'Fabric') { $seen{fabric} = 1; push @mods, $m; next; }
    if ($m->{type} eq 'FabricMod') {
        my ($name) = $m->{id} =~ /^[^:]+:([^:]+):/;
        next unless grep { $_ eq $name } @KEEP_MODS;
        $seen{$name} = 1; push @mods, $m; next;
    }
    if ($m->{type} eq 'File' && $keepFile{ $m->{artifact}{path} // '' }) { $seen{ $m->{artifact}{path} } = 1; push @files, $m; }
}
for ('fabric', @KEEP_MODS, @KEEP_FILES) { die "바탕 목록에 없음: $_\n" unless $seen{$_}; }

# 전용 모드 (mods/<이름>-<버전>.jar)
for my $jar (sort glob('mods/*.jar')) {
    my ($b) = $jar =~ m{mods/(.+)\.jar$};
    my ($art, $ver) = $b =~ /^(.+?)-(\d[\w.\-]*)$/ or die "모드 파일 이름은 <이름>-<버전>.jar: $jar\n";
    die "이름에 + 금지: $jar\n" if $b =~ /\+/;
    push @mods, { id => "kr.dabi.zsurvival:$art:$ver\@jar", name => "mods/$b.jar", type => 'FabricMod',
                  artifact => { sums($jar), url => "$RAW/mods/$b.jar" } };
}

# 설정 파일: [게임 폴더 안 경로, files/ 의 원본, 갱신 방식]
my @CONF = (['options.txt', 'files/options.txt', 'seed'],
            ['shaderpacks/ComplementaryUnbound_r5.5.1.zip.txt', 'files/ComplementaryUnbound_r5.5.1-931b52d3fd50.zip.txt', 'seed'],
            ['config/magiccodex/launcher/client-defaults.json', 'files/client-defaults.json', 'managed']);
mkdir 'files/h';
unlink glob('files/h/*');
for my $c (@CONF) {
    my ($path, $src, $policy) = @$c;
    my %s = sums($src);
    (my $leaf = $path) =~ s{.*/}{};
    my ($stem, $ext) = $leaf =~ /^(.*?)(\.[^.]+)$/;
    my $copy = "files/h/$stem-" . substr($s{SHA256}, 0, 12) . $ext;
    copy($src, $copy) or die $!;
    push @files, { id => $path, name => $path, type => 'File', updatePolicy => $policy,
                   artifact => { %s, path => $path, url => "$RAW/$copy" } };
}

my $server = {
    id => 'zsurvival-1.21.11', name => $NAME, description => 'Minecraft 1.21.11 (Fabric) · 쿼터뷰 좀비 서바이벌',
    icon => "$RAW/server-icon.png", version => '1.0.0', address => $ADDRESS, minecraftVersion => '1.21.11',
    mainServer => JSON::PP::true, autoconnect => JSON::PP::true,
    javaOptions => $from->{javaOptions}, modules => [@mods, @files],
};
open my $o, '>:raw', 'distribution.json' or die $!;
print $o JSON::PP->new->utf8->canonical->pretty->encode({ version => '1.0.0', rss => '', servers => [$server] });
close $o;
printf "모드 %d개, 파일 %d개\n", scalar @mods, scalar @files;
