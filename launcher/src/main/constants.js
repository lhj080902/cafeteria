'use strict';

/** 런처가 고르게 해 주는 Minecraft 버전 (화면 순서), 처음에 쓰는 버전, 로더. 버전마다의 고정값은 아래 VERSIONS. */
const SUPPORTED_MINECRAFT = ['1.20.1', '1.21.4', '26.3', '26.4', '26.4.1'];
const DEFAULT_MINECRAFT = '1.21.4';
const LOADERS = ['fabric', 'vanilla', 'optifine'];

/** 모든 버전이 함께 쓰는 Fabric 로더. 모드(mod/gradle.properties)와 같은 로더 버전으로 맞춰 둔다. */
const LOADER_VERSION = '0.20.1';

/** 버전마다 다른 Fabric 라이브러리는 intermediary 뿐이고 (26.x 는 아예 없다), 나머지는 같다. */
const FABRIC_COMMON_LIBRARIES = [
  { name: 'org.ow2.asm:asm:9.10.1', sha1: 'ada2141c0cc52ee8f5c48cd5fa4ce0e794f22236', size: 126151 },
  { name: 'org.ow2.asm:asm-analysis:9.10.1', sha1: '8d49f14d51f632cb1d87c88d1ceaf50db0d8af1b', size: 35140 },
  { name: 'org.ow2.asm:asm-commons:9.10.1', sha1: '4229e4c55fd8e01c23f9fe9884075cc628aacc50', size: 74840 },
  { name: 'org.ow2.asm:asm-tree:9.10.1', sha1: 'e244332a17564c1d1572449399a842de35881be2', size: 51958 },
  { name: 'org.ow2.asm:asm-util:9.10.1', sha1: '7bb9d450e8d4cbf9f9e04096c44bbfe7fba80b15', size: 95628 },
  { name: 'net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7', sha1: '0cef8519a91129d0c21fa03bb9378f0e8ca810e5', size: 1551593 },
];
const FABRIC_LOADER_LIBRARY = { name: `net.fabricmc:fabric-loader:${LOADER_VERSION}`, sha1: '7c7f9831e9f27b303d5d08decb5f4258a9f03296', size: 1988880 };

const mavenFabricApi = (version, sha1, sha512) => ({
  version,
  fileName: `fabric-api-${version}.jar`,
  url: `https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/${version}/fabric-api-${version}.jar`,
  sha1,
  sha512,
});

/**
 * 버전마다 고정한 값. 주소가 내용의 sha1 로 정해지는 파일은 내용이 바뀌지 않는다.
 * cafeteria: Cafeteria 모드가 있는 버전인가. constants.test.js 가 서버의 지금 내용과 비교한다.
 * optifine: 그 버전의 옵티파인 정식판 (정식판이 없으면 null). 런처는 옵티파인을 받지 않는다 (재배포 금지). 사용자가 optifine.net 에서 받은
 *   파일이 크기·sha1 과 같을 때만 쓰고, 그 jar 의 Patcher 로 만든 라이브러리는 내용 지문(libraryDigest, optifine.js 의 contentDigest)으로 확인한다.
 *   새 판은 런처 업데이트로 더한다.
 */
const VERSIONS = {
  '1.20.1': {
    minecraft: '1.20.1',
    cafeteria: true,
    versionJson: {
      url: 'https://piston-meta.mojang.com/v1/packages/1da946f192ba586dbbd2b60f1283493caa532a42/1.20.1.json',
      sha1: '1da946f192ba586dbbd2b60f1283493caa532a42',
    },
    javaRuntime: {
      component: 'java-runtime-gamma',
      version: '17.0.21.1-1',
      manifestUrl: 'https://piston-meta.mojang.com/v1/packages/5d9c7ff216ad4caeb0da99fb306bc0195d594b6a/manifest.json',
      sha1: '5d9c7ff216ad4caeb0da99fb306bc0195d594b6a',
    },
    fabricLibraries: [
      ...FABRIC_COMMON_LIBRARIES,
      { name: 'net.fabricmc:intermediary:1.20.1', sha1: '97d0bff94981e37bd7a4362deee53c9a84e3fb21', size: 573365 },
      FABRIC_LOADER_LIBRARY,
    ],
    fabricApi: mavenFabricApi(
      '0.92.13+1.20.1',
      '075a98bb7ad393f2965f10a129302074e1d61074',
      'fbb0b2f252a5495a65a14f0a12ae850584b0504b0690aaf10442a22c518e1563456605b892889f334ac3b5c78d215c70ddb50483a463f59682689ad8997bf3ff',
    ),
    optifine: { build: 'HD_U_I6', fileName: 'OptiFine_1.20.1_HD_U_I6.jar', size: 7145205, sha1: '227914ab1037762eae44a2e66a568b87d7a02365', libraryDigest: '591ff04f5db0f1bd2245169257df9e2f005721b2' },
  },

  '1.21.4': {
    minecraft: '1.21.4',
    cafeteria: true,
    versionJson: {
      url: 'https://piston-meta.mojang.com/v1/packages/c88775961e316f2be09859c54e13017660ee7770/1.21.4.json',
      sha1: 'c88775961e316f2be09859c54e13017660ee7770',
    },
    /** 1.21.4 는 java-runtime-delta(Java 21)를 요구한다. */
    javaRuntime: {
      component: 'java-runtime-delta',
      version: '21.0.7',
      manifestUrl: 'https://piston-meta.mojang.com/v1/packages/cb4394a27089d19f65d5baa6cf0482c27c3c7865/manifest.json',
      sha1: 'cb4394a27089d19f65d5baa6cf0482c27c3c7865',
    },
    fabricLibraries: [
      ...FABRIC_COMMON_LIBRARIES,
      { name: 'net.fabricmc:intermediary:1.21.4', sha1: 'de610a8c6216662541bf345ba07ab8d099e1ec25', size: 701826 },
      FABRIC_LOADER_LIBRARY,
    ],
    fabricApi: mavenFabricApi(
      '0.119.4+1.21.4',
      '1c7871b6af04edc8b8f0dbad12606d67f6118a11',
      '16b679f6a42549ca3b6bc147de710b2c8ba2d5e4661ed88df22782c05a4a5f6c1163d7b13867687ed91acde0fdfe5a5037d05662431c946865b58396284e7ee7',
    ),
    optifine: { build: 'HD_U_J3', fileName: 'OptiFine_1.21.4_HD_U_J3.jar', size: 7423659, sha1: 'bcc6a7a140320566a985b1499a59fcb085255d14', libraryDigest: '8201ba68c2f72bb53824b941188906559b99320e' },
  },

  '26.3': {
    minecraft: '26.3',
    cafeteria: true,
    versionJson: {
      url: 'https://piston-meta.mojang.com/v1/packages/1b9e8c024b5f63994b6fe842d1adec0ea25bc264/26.3.json',
      sha1: '1b9e8c024b5f63994b6fe842d1adec0ea25bc264',
    },
    javaRuntime: {
      component: 'java-runtime-epsilon',
      version: '25.0.5.1-1',
      manifestUrl: 'https://piston-meta.mojang.com/v1/packages/d441e0e6d05f3cb87d3c522fa257734ea3c4260c/manifest.json',
      sha1: 'd441e0e6d05f3cb87d3c522fa257734ea3c4260c',
    },
    /** 26.3 은 intermediary 가 없다 (난독화되지 않은 버전). */
    fabricLibraries: [...FABRIC_COMMON_LIBRARIES, FABRIC_LOADER_LIBRARY],
    /** 0.169.0+26.3 이 더 새롭지만 Modrinth 에서 beta 라서, 마지막 release 인 0.168.0 을 쓴다. */
    fabricApi: mavenFabricApi(
      '0.168.0+26.3',
      'fcbba93cdddf717dcd35238370f1798ebb7dae46',
      '5637dc2caeb6b1c397340f8066b4ec3db442ba1b1a4801a10a8f76e9466b2fd7bae0da856fd7cc38d1f32d0b40d530e3e5b18395e4eb26f9f54c86089e771e21',
    ),
    /** 26.3 용 옵티파인은 미리보기판(HD U K3 pre)만 있다. 정식판이 나오면 더한다. */
    optifine: null,
  },

  '26.4': {
    minecraft: '26.4',
    cafeteria: true,
    /** 에셋 색인(36)이 26.4.1 과 같은 것을 가리키는 판이어야 한다. 색인 파일 하나를 두 버전이 함께 써서, 다르면 버전을 오갈 때마다 다시 받는다. */
    versionJson: {
      url: 'https://piston-meta.mojang.com/v1/packages/939140a66838424aa7b3e2e2457bdfba2577f29c/26.4.json',
      sha1: '939140a66838424aa7b3e2e2457bdfba2577f29c',
    },
    javaRuntime: {
      component: 'java-runtime-epsilon',
      version: '25.0.5.1-1',
      manifestUrl: 'https://piston-meta.mojang.com/v1/packages/d441e0e6d05f3cb87d3c522fa257734ea3c4260c/manifest.json',
      sha1: 'd441e0e6d05f3cb87d3c522fa257734ea3c4260c',
    },
    /** 26.4 도 intermediary 가 없다 (난독화되지 않은 버전). */
    fabricLibraries: [...FABRIC_COMMON_LIBRARIES, FABRIC_LOADER_LIBRARY],
    /** 0.169.3+26.4.1 은 Modrinth 에서 beta 라서 release 인 0.169.3+26.4 를 쓴다. */
    fabricApi: mavenFabricApi(
      '0.169.3+26.4',
      'ede5bb9554c0e693211e94fd600bc047c40cc0f4',
      '4c9ff353ab454881448714bbbeceff68578822fb18455b6f2cd980ab43b3398b00a4bae06957c7f9bdc9ae3b800f27968530100f810eb194cb45cb32245b2f55',
    ),
    /** 26.4 용 옵티파인 정식판은 아직 없다. */
    optifine: null,
  },

  '26.4.1': {
    minecraft: '26.4.1',
    cafeteria: true,
    versionJson: {
      url: 'https://piston-meta.mojang.com/v1/packages/2e78ccd27d8b41f8450ba452a9d47689ee544578/26.4.1.json',
      sha1: '2e78ccd27d8b41f8450ba452a9d47689ee544578',
    },
    javaRuntime: {
      component: 'java-runtime-epsilon',
      version: '25.0.5.1-1',
      manifestUrl: 'https://piston-meta.mojang.com/v1/packages/d441e0e6d05f3cb87d3c522fa257734ea3c4260c/manifest.json',
      sha1: 'd441e0e6d05f3cb87d3c522fa257734ea3c4260c',
    },
    /** 26.4.1 도 intermediary 가 없다 (난독화되지 않은 버전). */
    fabricLibraries: [...FABRIC_COMMON_LIBRARIES, FABRIC_LOADER_LIBRARY],
    fabricApi: mavenFabricApi(
      '0.170.1+26.4.1',
      'd78a69488620b6a8b3cd890c750adc2ebd03b312',
      '376b56e67cd1fba6d07580b5fe905e7a8ae9b624aa19ea5014cee05e077c72153f50a03b6c23dc8f3f28069c86418260149201a787eb21a7aed4c07852d0f5f4',
    ),
    /** 26.4.1 용 옵티파인 정식판은 아직 없다. */
    optifine: null,
  },
};

module.exports = {
  SUPPORTED_MINECRAFT,
  DEFAULT_MINECRAFT,
  LOADERS,
  LOADER_VERSION,
  VERSIONS,

  /**
   * Fabric 로더 실행 구성 (모든 버전 공통). 각 버전의 Fabric 메타(versions.js 의 fabricProfileUrl)의 내용을 옮겨 고정한 것이다
   * (그 JSON 은 고정할 해시가 없다). LOADER_VERSION 을 바꾸면 여기와 VERSIONS 의 라이브러리도 같이 바꾼다.
   */
  FABRIC_LOADER: {
    version: LOADER_VERSION,
    mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient',
    jvmArgs: ['-XX:+UnlockDiagnosticVMOptions', '-XX:-UseBASE64Intrinsics', '-DFabricMcEmu= net.minecraft.client.main.Main '],
    mavenUrl: 'https://maven.fabricmc.net/',
  },

  /**
   * 옵티파인 실행 구성 (버전 공통). 옵티파인 설치기가 공식 런처에 만드는 버전과 같다: launchwrapper 로 띄우고 OptiFineTweaker 를 넘긴다.
   * launchwrapper-of 는 옵티파인 jar 안에 들어 있는 것을 꺼내 쓴다 (두 판에서 같은 파일). 받는 곳은 브라우저로 열어 주기만 한다.
   */
  OPTIFINE: {
    mainClass: 'net.minecraft.launchwrapper.Launch',
    tweakClass: 'optifine.OptiFineTweaker',
    launchwrapper: { version: '2.3', entry: 'launchwrapper-of-2.3.jar', size: 15930, sha1: '073b25f1667904d481b10f706288c95ea9656f0c' },
    downloadsPage: 'https://optifine.net/downloads',
  },

  /** Fabric API 를 찾을 때 쓰는 프로젝트 id (모드 검색에서 "이미 들어 있는 것" 으로 알아본다). */
  FABRIC_API_PROJECT: {
    modrinthProjectId: 'P7dR8mSH',
    curseforgeProjectId: '306612',
  },

  /** 공식 런처의 launcher_profiles.json 안에서 쓰는 프로필 키와 표시 이름. */
  PROFILE_KEY: 'cafeteria-client',
  PROFILE_NAME: 'Cafeteria',

  /** 런처가 직접 관리해서 사용자가 끄거나 지울 수 없는 모드의 fabric.mod.json id. */
  BUILTIN_MOD_IDS: ['cafeteria', 'fabric-api'],
  CAFETERIA_MOD_ID: 'cafeteria',
  CAFETERIA_MOD_FILE_PREFIX: 'cafeteria-client-',

  /**
   * Cafeteria 모드에 같은 기능이 들어 있어 함께 쓰면 안 되는 모드의 fabric.mod.json id (FastPack, 잠수크래프트 연동, FPS 시험판).
   * 모드는 이 id 로만 알아본다. 런처는 이런 모드를 켜거나 추가하지 못하게 하고, 켜져 있으면 플레이 전에 꺼 둔다.
   */
  SUPERSEDED_MOD_IDS: ['fastpack', 'jamsucraft', 'cafeteria-fps-test'],

  USER_AGENT: 'CafeteriaLauncher/2.9.0',

  /** 새 버전 설치 파일이 올라오는 곳 (자동 업데이트를 지원하지 않는 실행 방식에서 안내하는 페이지). */
  RELEASES_URL: 'https://github.com/lhj080902/cafeteria/releases/latest',

  /** 다운로드를 허용하는 호스트. 검색 결과에 다른 주소가 들어 있어도 여기 없는 곳에서는 받지 않는다. */
  DOWNLOAD_HOSTS: ['cdn.modrinth.com', 'edge.forgecdn.net', 'mediafilez.forgecdn.net', 'maven.fabricmc.net', 'piston-meta.mojang.com', 'piston-data.mojang.com', 'libraries.minecraft.net', 'resources.download.minecraft.net'],

  /** 스킨·망토 텍스처를 받을 수 있는 호스트. */
  TEXTURE_HOSTS: ['textures.minecraft.net'],

  /**
   * Microsoft 로그인에 쓰는 우리 앱 (Azure 에 등록한 "Cafeteria Launcher"). 새 로그인은 모두 이 앱으로 한다.
   * Mojang 의 허용 목록에 오른 ID 다. 다른 ID 로 바꾸면 허가를 새로 받을 때까지 Minecraft 토큰을 받는 단계가 403 으로 거절된다 (docs/HANDOFF.md).
   * redirectUri 는 Azure 에 등록한 것과 글자까지 같아야 한다.
   */
  MSA: {
    clientId: 'dfa48b9f-a7ce-4653-a0b8-c574c2f1f0a1',
    redirectUri: 'https://login.microsoftonline.com/consumers/oauth2/nativeclient',
    scope: 'XboxLive.signin offline_access',
    authorizeUrl: 'https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize',
    tokenUrl: 'https://login.microsoftonline.com/consumers/oauth2/v2.0/token',
  },

  /** 우리 앱을 등록하기 전에 쓰던 마인크래프트 공식 런처의 공개 앱 ID. 그때 저장한 로그인은 이 앱으로만 갱신되므로 갱신에만 쓴다. */
  OLD_MSA: {
    clientId: '00000000402b5328',
    redirectUri: 'https://login.live.com/oauth20_desktop.srf',
    tokenUrl: 'https://login.live.com/oauth20_token.srf',
  },

  /** 런처에서 기본 브라우저로 열 수 있는 사이트. */
  EXTERNAL_HOSTS: ['modrinth.com', 'www.curseforge.com', 'support.curseforge.com', 'console.curseforge.com', 'www.minecraft.net', 'github.com', 'optifine.net'],
};
