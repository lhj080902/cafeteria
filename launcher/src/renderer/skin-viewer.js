'use strict';

/*
 * 스킨 3D 미리보기 (SkinViewer).
 * 플레이어 모델(머리·몸·팔·다리와 그 겉층, 망토)을 CSS 3D 변환을 건 상자로 그린다. 외부 라이브러리나 WebGL 을 쓰지 않는다.
 * 상자의 면마다 스킨 그림의 한 부분을 background-size / background-position 으로 잘라 보여 준다.
 *
 * 좌표 (1 = 스킨 1픽셀): x 는 모델의 왼쪽(정면에서 보면 보는 사람의 오른쪽)이 +, y 는 아래가 +, z 는 모델의 정면(보는 사람 쪽)이 +.
 * 원점은 모델 한가운데다 (머리 꼭대기 -16, 발끝 +16).
 */
const SkinViewer = (() => {
  /** 처음 각도 (도): 조금 위에서 내려다보고, 모델의 왼쪽 옆이 조금 보이게 돌린 모습. */
  const DEFAULT_YAW = -28;
  const DEFAULT_PITCH = -12;
  /** 끌기 1픽셀마다 도는 각도 */
  const DRAG_DEGREES = 0.5;
  /** 망토가 어깨 높이에서 뒤로 기운 각도 */
  const CAPE_TILT = 10;
  /** 모델이 들어가야 하는 상자 (스킨 픽셀): 키 32.5 에 돌렸을 때 원근으로 커지는 몫과 여백을 더했다. 상자가 이보다 작으면 모델을 줄인다. */
  const FIT_HEIGHT = 40;
  const FIT_WIDTH = 24;
  /** 메인 프로세스가 주는 텍스처 형식. 이것 말고는 그리지 않는다. */
  const PNG_DATA_URL = /^data:image\/png;base64,[A-Za-z0-9+/]+=*$/;

  const clamp = (value, min, max) => Math.min(max, Math.max(min, value));
  const round = (value) => Math.round(value * 1000) / 1000;
  const px = (value) => `${round(value)}px`;
  const translate = ([x, y, z], scale) => `translate3d(${px(x * scale)}, ${px(y * scale)}, ${px(z * scale)})`;

  /**
   * 상자 하나의 면 여섯 개. uv 는 그림에서 상자가 시작하는 곳, size 는 [가로, 세로, 깊이] (스킨 픽셀).
   * 그림 배치(원점 u,v, 크기 w,h,d): 위 (u+d, v), 아래 (u+d+w, v), 오른쪽 (u, v+d), 앞 (u+d, v+d), 왼쪽 (u+d+w, v+d), 뒤 (u+2d+w, v+d).
   * "오른쪽"은 모델의 오른쪽(-x) 면이다. 아래 면은 그림을 위아래 뒤집어 붙인다.
   * inflate 는 겉층을 부풀리는 양이다 (면은 커지고 그림 영역은 그대로). mirror 는 64x32 옛 스킨의 왼팔·왼다리처럼 오른쪽 그림을 좌우 대칭으로 쓴다.
   */
  function boxFaces({ uv: [u, v], size: [w, h, d], inflate = 0, mirror = false, outer = false }) {
    const W = w + 2 * inflate;
    const H = h + 2 * inflate;
    const D = d + 2 * inflate;
    const right = [u, v + d, d, h];
    const left = [u + d + w, v + d, d, h];

    return [
      { name: 'front', size: [W, H], transform: (s) => `translateZ(${px((D / 2) * s)})`, region: [u + d, v + d, w, h] },
      { name: 'back', size: [W, H], transform: (s) => `rotateY(180deg) translateZ(${px((D / 2) * s)})`, region: [u + 2 * d + w, v + d, w, h] },
      { name: 'right', size: [D, H], transform: (s) => `rotateY(-90deg) translateZ(${px((W / 2) * s)})`, region: mirror ? left : right },
      { name: 'left', size: [D, H], transform: (s) => `rotateY(90deg) translateZ(${px((W / 2) * s)})`, region: mirror ? right : left },
      { name: 'top', size: [W, D], transform: (s) => `rotateX(90deg) translateZ(${px((H / 2) * s)})`, region: [u + d, v, w, d] },
      { name: 'bottom', size: [W, D], transform: (s) => `rotateX(-90deg) translateZ(${px((H / 2) * s)})`, region: [u + d + w, v, w, d], flipY: true },
    ].map((face) => ({ ...face, flipX: mirror, outer }));
  }

  /**
   * 모델의 부위: 이름, 가운데 위치, 상자들. legacy 는 64x32 옛 스킨(겉층은 모자뿐, 왼팔·왼다리는 오른쪽을 대칭), slim 은 팔 폭 3.
   * 슬림 팔은 Minecraft 처럼 0.5 낮게 붙는다.
   */
  function modelParts(legacy, slim) {
    const arm = slim ? 3 : 4;
    const armX = slim ? 5.5 : 6;
    const armY = slim ? -1.5 : -2;
    const box = (u, v, size, extra = {}) => ({ uv: [u, v], size, ...extra });
    const sleeve = (u, v, size) => (legacy ? null : box(u, v, size, { inflate: 0.25, outer: true }));
    const parts = [
      { name: 'head', center: [0, -12, 0], boxes: [box(0, 0, [8, 8, 8]), box(32, 0, [8, 8, 8], { inflate: 0.5, outer: true })] },
      { name: 'body', center: [0, -2, 0], boxes: [box(16, 16, [8, 12, 4]), sleeve(16, 32, [8, 12, 4])] },
      { name: 'right-arm', center: [-armX, armY, 0], boxes: [box(40, 16, [arm, 12, 4]), sleeve(40, 32, [arm, 12, 4])] },
      {
        name: 'left-arm',
        center: [armX, armY, 0],
        boxes: legacy ? [box(40, 16, [arm, 12, 4], { mirror: true })] : [box(32, 48, [arm, 12, 4]), sleeve(48, 48, [arm, 12, 4])],
      },
      { name: 'right-leg', center: [-2, 10, 0], boxes: [box(0, 16, [4, 12, 4]), sleeve(0, 32, [4, 12, 4])] },
      {
        name: 'left-leg',
        center: [2, 10, 0],
        boxes: legacy ? [box(0, 16, [4, 12, 4], { mirror: true })] : [box(16, 48, [4, 12, 4]), sleeve(0, 48, [4, 12, 4])],
      },
    ];

    return parts.map((part) => ({ ...part, boxes: part.boxes.filter(Boolean) }));
  }

  /** 면 하나. texWidth·texHeight 는 그림 크기를 가로 64 기준으로 맞춘 값이다 (그림 영역 좌표가 그 기준이라서). */
  function faceNode(face, scale, texWidth, texHeight, kind) {
    const node = document.createElement('div');
    node.className = `skin-face${face.outer ? ' outer' : ''}${kind === 'cape' ? ' cape' : ''}`;
    node.dataset.face = face.name;
    node.dataset.layer = face.outer ? 'outer' : 'inner';

    const width = face.size[0] * scale;
    const height = face.size[1] * scale;
    const [x, y, regionWidth, regionHeight] = face.region;
    node.style.width = px(width);
    node.style.height = px(height);
    node.style.left = px(-width / 2);
    node.style.top = px(-height / 2);
    node.style.transform = face.transform(scale);

    // 뒤집는 면은 그림을 안쪽 칸에 붙여서 그 칸만 뒤집는다. 면 자체에 음수 배율을 주면 앞뒷면 판정이 바뀌어 보이지 않을 수 있다.
    let painted = node;

    if (face.flipX || face.flipY) {
      painted = document.createElement('div');
      painted.className = 'skin-face-flip';
      painted.style.transform = `scale(${face.flipX ? -1 : 1}, ${face.flipY ? -1 : 1})`;
      node.classList.add('flipped');
      node.append(painted);
    }

    painted.style.backgroundSize = `${px((texWidth * width) / regionWidth)} ${px((texHeight * height) / regionHeight)}`;
    painted.style.backgroundPosition = `${px((-x * width) / regionWidth)} ${px((-y * height) / regionHeight)}`;
    return node;
  }

  function partNode(name, transform) {
    const node = document.createElement('div');
    node.className = 'skin-part';
    node.dataset.part = name;
    node.style.transform = transform;
    return node;
  }

  /**
   * 텍스처를 읽어 크기와, 캔버스로 다시 저장한 PNG 주소를 돌려준다.
   * 다시 저장하면 원본 파일에 붙은 덧붙임 데이터가 빠져서, 수십 개의 면이 같은 주소를 들고 있어도 작다.
   */
  function loadTexture(url) {
    return new Promise((resolve, reject) => {
      if (typeof url !== 'string' || !PNG_DATA_URL.test(url)) {
        reject(new Error('지원하지 않는 텍스처 주소'));
        return;
      }

      const image = new Image();
      image.onload = () => {
        if (!image.naturalWidth || !image.naturalHeight) {
          reject(new Error('빈 텍스처'));
          return;
        }

        const canvas = document.createElement('canvas');
        canvas.width = image.naturalWidth;
        canvas.height = image.naturalHeight;
        canvas.getContext('2d').drawImage(image, 0, 0);
        resolve({ url: canvas.toDataURL('image/png'), width: image.naturalWidth, height: image.naturalHeight });
      };
      image.onerror = () => reject(new Error('텍스처를 읽지 못함'));
      image.src = url;
    });
  }

  class SkinViewer {
    /** 텍스처 형식 검사. app.js 도 망토 견본을 그리기 전에 이것으로 확인한다. */
    static PNG_DATA_URL = PNG_DATA_URL;

    /**
     * @param {HTMLElement} container 미리보기를 넣을 곳 (크기는 이 요소를 따른다)
     * @param {{scale?: number, interactive?: boolean}} options scale 은 스킨 1픽셀의 화면 크기(px), interactive 면 끌어서 돌리고 두 번 눌러 처음 각도로
     */
    constructor(container, { scale = 6, interactive = false } = {}) {
      this.scale = scale;
      this.variant = 'classic';
      /** 읽은 스킨: { source(받은 주소), url(그릴 주소), width, height } */
      this.skin = null;
      this.cape = null;
      this.skinRequest = 0;
      this.capeRequest = 0;
      this.yaw = DEFAULT_YAW;
      this.pitch = DEFAULT_PITCH;
      this.drag = null;
      this.destroyed = false;

      this.root = document.createElement('div');
      this.root.className = interactive ? 'skin-viewer interactive' : 'skin-viewer';
      this.root.dataset.ready = 'false';
      // 원근은 모델 크기에 맞춘다 (모델 키의 약 4배 거리에서 보는 정도).
      this.root.style.perspective = px(scale * 130);
      this.model = document.createElement('div');
      this.model.className = 'skin-viewer-model';
      this.root.append(this.model);
      container.append(this.root);
      this.applyRotation();
      // 상자가 모델보다 작으면(창이 낮아 큰 미리보기 칸이 줄어든 때) 모델을 줄여서 잘리지 않게 한다.
      this.resizeObserver = new ResizeObserver(() => this.fit());
      this.resizeObserver.observe(this.root);

      this.listeners = {};

      if (interactive) {
        // 끌기는 pointer capture 로 받는다: 미리보기 밖으로 나가도 계속 돌고, 어디서 버튼을 놓든 끝난다.
        this.listeners = {
          pointerdown: (event) => this.startDrag(event),
          pointermove: (event) => this.moveDrag(event),
          pointerup: (event) => this.endDrag(event),
          pointercancel: (event) => this.endDrag(event),
          lostpointercapture: (event) => this.endDrag(event),
          dblclick: () => this.reset(),
        };

        for (const [name, listener] of Object.entries(this.listeners)) {
          this.root.addEventListener(name, listener);
        }
      }
    }

    /** 스킨을 바꾼다. 주소가 없으면(null) 빈 미리보기가 된다. 그림은 읽는 대로 바뀐다 (비동기). */
    setSkin(textureDataUrl, variant) {
      this.variant = variant === 'slim' ? 'slim' : 'classic';
      const request = ++this.skinRequest;

      if (!textureDataUrl) {
        this.skin = null;
        this.build();
        return;
      }

      if (this.skin && this.skin.source === textureDataUrl) {
        this.build();
        return;
      }

      this.root.dataset.ready = 'false';
      loadTexture(textureDataUrl).then(
        (texture) => {
          if (request === this.skinRequest && !this.destroyed) {
            this.skin = { source: textureDataUrl, ...texture };
            this.build();
          }
        },
        () => {
          if (request === this.skinRequest && !this.destroyed) {
            this.skin = null;
            this.build();
          }
        },
      );
    }

    /** 망토를 바꾼다. null 이면 망토 없이 그린다. */
    setCape(textureDataUrl) {
      const request = ++this.capeRequest;

      if (!textureDataUrl) {
        if (this.cape) {
          this.cape = null;
          this.build();
        }

        return;
      }

      if (this.cape && this.cape.source === textureDataUrl) {
        return;
      }

      loadTexture(textureDataUrl).then(
        (texture) => {
          if (request === this.capeRequest && !this.destroyed) {
            this.cape = { source: textureDataUrl, ...texture };
            this.build();
          }
        },
        () => {
          if (request === this.capeRequest && !this.destroyed) {
            this.cape = null;
            this.build();
          }
        },
      );
    }

    /** 모델(팔 폭)을 바꾼다: 'classic' 또는 'slim'. */
    setVariant(variant) {
      const next = variant === 'slim' ? 'slim' : 'classic';

      if (next !== this.variant) {
        this.variant = next;
        this.build();
      }
    }

    /** 처음 각도로 되돌린다. */
    reset() {
      this.yaw = DEFAULT_YAW;
      this.pitch = DEFAULT_PITCH;
      this.applyRotation();
    }

    /** 미리보기를 없앤다. 읽고 있던 그림이 늦게 와도 그리지 않는다. */
    destroy() {
      this.destroyed = true;
      this.resizeObserver.disconnect();

      for (const [name, listener] of Object.entries(this.listeners)) {
        this.root.removeEventListener(name, listener);
      }

      this.root.remove();
    }

    startDrag(event) {
      if (event.button !== 0 || this.drag) {
        return;
      }

      this.root.setPointerCapture(event.pointerId);
      this.drag = { id: event.pointerId, x: event.clientX, y: event.clientY, yaw: this.yaw, pitch: this.pitch };
      this.root.classList.add('dragging');
    }

    moveDrag(event) {
      if (!this.drag || event.pointerId !== this.drag.id) {
        return;
      }

      // 좌우는 끝없이 돌고, 위아래는 바로 위·바로 아래에서 멈춘다. 아래로 끌면 윗면이 보인다.
      this.yaw = this.drag.yaw + (event.clientX - this.drag.x) * DRAG_DEGREES;
      this.pitch = clamp(this.drag.pitch - (event.clientY - this.drag.y) * DRAG_DEGREES, -90, 90);
      this.applyRotation();
    }

    endDrag(event) {
      if (!this.drag || event.pointerId !== this.drag.id) {
        return;
      }

      this.drag = null;
      this.root.classList.remove('dragging');

      if (this.root.hasPointerCapture(event.pointerId)) {
        this.root.releasePointerCapture(event.pointerId);
      }
    }

    applyRotation() {
      this.model.style.transform = `rotateX(${round(this.pitch)}deg) rotateY(${round(this.yaw)}deg)`;
    }

    /** 상자 크기에 맞춰 모델을 줄인다 (키우지는 않는다). 줄이는 값은 transform 이 아니라 scale 에 둔다. */
    fit() {
      const { clientWidth, clientHeight } = this.root;

      // 그리지 않는 동안(content-visibility 로 건너뛴 카드 등)에는 크기가 0 이다. 그때는 그대로 둔다.
      if (clientWidth === 0 || clientHeight === 0) {
        return;
      }

      const fit = round(Math.min(1, clientHeight / (this.scale * FIT_HEIGHT), clientWidth / (this.scale * FIT_WIDTH)));
      this.model.style.scale = fit < 1 ? `${fit} ${fit} ${fit}` : '';
    }

    build() {
      const { scale, skin } = this;
      this.model.replaceChildren();
      this.root.classList.toggle('is-empty', !skin);
      this.root.dataset.ready = String(Boolean(skin));
      this.root.dataset.variant = this.variant;

      if (!skin) {
        delete this.root.dataset.format;
        this.root.style.removeProperty('--skin-texture');
        this.root.style.removeProperty('--cape-texture');
        return;
      }

      // 그림 영역 좌표는 가로 64 기준이다. 높이가 가로의 절반이면 64x32 옛 스킨이다.
      const texHeight = (64 * skin.height) / skin.width;
      const legacy = texHeight === 32;
      this.root.dataset.format = legacy ? '64x32' : '64x64';
      this.root.style.setProperty('--skin-texture', `url("${skin.url}")`);

      for (const part of modelParts(legacy, this.variant === 'slim')) {
        const node = partNode(part.name, translate(part.center, scale));

        for (const box of part.boxes) {
          for (const face of boxFaces(box)) {
            node.append(faceNode(face, scale, 64, texHeight, 'skin'));
          }
        }

        this.model.append(node);
      }

      if (!this.cape) {
        this.root.style.removeProperty('--cape-texture');
        return;
      }

      // 망토: 등 뒤(겉옷 층 바로 바깥), 어깨 높이에 위 끝을 붙이고 뒤로 기울인다.
      // 상자를 180° 돌려서, 그림의 앞면(1,1)이 바깥(뒤에서 보이는 쪽), 뒷면(12,1)이 등 쪽을 향하게 한다.
      this.root.style.setProperty('--cape-texture', `url("${this.cape.url}")`);
      const capeHeight = (64 * this.cape.height) / this.cape.width;
      const cape = partNode('cape', `${translate([0, -8, -2.3], scale)} rotateX(${-CAPE_TILT}deg)`);
      const capeBox = partNode('cape-box', `${translate([0, 8, -0.5], scale)} rotateY(180deg)`);

      for (const face of boxFaces({ uv: [0, 0], size: [10, 16, 1] })) {
        capeBox.append(faceNode(face, scale, 64, capeHeight, 'cape'));
      }

      cape.append(capeBox);
      this.model.append(cape);
    }
  }

  return SkinViewer;
})();
