use strict; use JSON::PP; use Digest::MD5; use Digest::SHA;
my ($dist,$prof,$jsonurl)=@ARGV;
sub rd{local $/;open my $f,'<:raw',shift or die;<$f>}
sub art{ my ($url,$file)=@_; my $d=rd($file);
  return {MD5=>Digest::MD5::md5_hex($d),SHA256=>Digest::SHA::sha256_hex($d),size=>length($d)+0,url=>$url} }
sub get{ my ($url)=@_; my $f="C:/dgtmp/fl/dl.bin"; system("curl","-sfL","-o",$f,$url)==0 or die "받기 실패 $url"; return art($url,$f) }
sub murl{ my ($n)=@_; my ($g,$a,$v)=split /:/,$n; $g=~s#\.#/#g; "https://maven.fabricmc.net/$g/$a/$v/$a-$v.jar" }
my $j=JSON::PP->new->utf8->pretty->canonical;
my $d=decode_json(rd($dist)); my $p=decode_json(rd($prof));
my $m=$d->{servers}[0]{modules}[0];
my ($lv)=grep {$_->{name}=~/^net\.fabricmc:fabric-loader:/} @{$p->{libraries}}; my $lid=$lv->{name};
$m->{id}=$lid; $m->{artifact}=get(murl($lid));
my %old=map {$_->{id}=>$_} @{$m->{subModules}};
my @subs=({id=>$p->{id},name=>"Official Fabric profile",type=>"VersionManifest",artifact=>art($jsonurl,$prof)});
for my $l (@{$p->{libraries}}){ next if $l->{name} eq $lid;
  if($old{$l->{name}}){ push @subs,$old{$l->{name}}; next }
  my (undef,$a)=split /:/,$l->{name};
  push @subs,{id=>$l->{name},name=>$a,type=>"Library",artifact=>get(murl($l->{name}))} }
$m->{subModules}=\@subs;
open my $o,'>:raw',$dist; print $o $j->encode($d); close $o;
print "로더 $lid, 하위 ".scalar(@subs)."개\n"; print "  $_->{id}\n" for @subs;
