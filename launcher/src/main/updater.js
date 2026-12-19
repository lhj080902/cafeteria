'use strict';

const fs = require('node:fs');

/*
 * 런처 자동 업데이트.
 *
 * GitHub 릴리스에 올린 새 설치 파일을 electron-updater 로 받아 둔다. 새 버전은 런처를 켤 때 한 번, 그 뒤로 켜 둔 동안에는 한 시간마다와
 * 한 시간 넘게 지난 뒤 런처 창으로 돌아왔을 때 확인한다 (startPeriodicChecks, checkIfDue). 받아 둔 것이 설치되는 길은 두 가지다.
 * ① 한가할 때 스스로 다시 시작: 런처가 하는 일이 없으면 곧 다시 시작한다고 알리고, 잠깐 뒤에 quitAndInstall(false, true) 로
 *    껐다가 새 버전으로 다시 켠다. "재시작해서 설치" 버튼도 같은 호출을 기다리지 않고 한다.
 *    켤 때나 직접 누른 확인이 찾은 버전만 이렇게 한다. 켜 둔 동안의 확인이 찾은 버전은 버튼과 ②에 맡긴다.
 *    스스로 하는 시도는 버전마다 한 번뿐이다. 설치가 끝나지 않고 같은 버전으로 다시 켜지면 버튼에 맡긴다 (createAttemptStore).
 *    시도했다는 기록을 읽거나 쓰지 못할 때도 스스로 설치하지 않고 버튼에 맡긴다 (켤 때마다 다시 시작하는 것을 막을 수 없으므로).
 * ② 런처를 끌 때 조용히 설치: 전부터 있던 autoInstallOnAppQuit. 게임을 띄우고 런처를 닫는 설정이면 이쪽으로 설치되는 일이 많다.
 *
 * 확인된 정도: 버튼을 눌러 quitAndInstall(false, true) 로 설치하는 것은 실제 Windows 에서 확인됐다 (1.2.2 → 1.3.0).
 * 스스로 다시 시작하는 판단(①)과 끌 때의 조용한 설치(②)는 실제 Windows 에서 해 본 적이 없다.
 *
 * - 설치 파일(Setup.exe)로 설치한 Windows 런처에서만 자동으로 설치된다.
 * - 압축본(zip)으로 쓰는 경우나 다른 OS에서는 새 버전이 있다는 것만 알려 주고 다운로드 페이지를 안내한다.
 * - Cafeteria 모드 jar 는 런처 안에 들어 있으므로, 런처가 업데이트되면 다음 플레이 때 모드도 함께 바뀐다.
 */

/**
 * 화면에 보여 줄 업데이트 상태.
 * @typedef {object} UpdateState
 * @property {'idle'|'unsupported'|'checking'|'up-to-date'|'available'|'downloading'|'ready'|'installing'|'error'} status
 *   'ready' 는 받아 두고 설치를 기다리는 상태, 'installing' 은 곧 스스로 다시 시작해서 설치한다고 알린 상태
 * @property {string} [version] 새 버전
 * @property {number} [percent] 다운로드 진행률(0~100)
 * @property {string} [message] 안내문
 * @property {'off'|'waiting'|'failed'} [auto] 'ready' 일 때만 있다. 스스로 설치하는 일이 어떻게 돼 있는지:
 *   'off' 는 하지 않음(자동 업데이트를 껐거나, 스스로 설치할 수 없는 런처이거나, 켜 둔 동안의 확인이 찾은 버전), 'waiting' 은 하던 일이 끝나면 함,
 *   'failed' 는 이 버전을 이미 한 번 시도함(시도 기록을 읽거나 쓰지 못한 때와, 버튼으로 설치를 시작했는데 런처가 꺼지지 않은 때도 이렇게 본다)
 * @property {boolean} [restarting] 'ready' 일 때만 있다. "재시작해서 설치" 버튼으로 설치를 시작해서 런처가 곧 꺼진다.
 *   이때의 안내문은 auto 가 아니라 이것을 따른다. 런처가 꺼지지 않으면 버튼을 다시 누를 수 있게 status 는 'ready' 로 둔다
 * @property {boolean} canInstall 이 런처가 스스로 설치까지 할 수 있는지
 */

/** 'ready' 상태의 안내문. auto 값마다 다르다. */
const READY_MESSAGES = {
  off: (version) => `새 버전 ${version} 준비 완료. 런처를 다시 시작하면 설치됩니다.`,
  waiting: (version) => `새 버전 ${version} 준비 완료. 하던 일이 끝나면 자동으로 설치합니다.`,
  failed: (version) => `새 버전 ${version} 준비 완료. 자동 설치가 끝나지 않았습니다. "재시작해서 설치"를 눌러 주세요.`,
};

/** 곧 다시 시작한다는 안내문. 스스로 설치한다고 알릴 때('installing')와 버튼으로 설치를 시작한 뒤(restarting)에 쓴다. */
const restartMessage = (version) => `새 버전 ${version} 을 설치합니다. 런처가 곧 다시 시작됩니다.`;

class UpdateManager {
  /**
   * @param {object} options
   * @param {boolean} options.supported electron-updater 를 쓸 수 있는 환경인지. 쓸 수 있으면 attach() 로 붙여 준다
   * @param {boolean} options.canInstall 설치 파일로 설치된 런처인지 (true 일 때만 자동으로 내려받아 설치)
   * @param {string} options.unsupportedReason canInstall 이나 supported 가 false 일 때의 안내문
   * @param {(state: UpdateState) => void} options.onChange 상태가 바뀔 때마다 호출
   * @param {() => boolean} [options.autoInstall] 받아 둔 업데이트를 스스로 설치해도 되는지 (자동 업데이트 설정)
   * @param {() => boolean} [options.isBusy] 런처가 지금 하는 일이 있는지. 있으면 스스로 다시 시작하지 않는다
   * @param {{read: () => string | null, write: (version: string) => void}} [options.attempts] 스스로 설치를 시도한 버전을 적어 두는 곳
   * @param {number} [options.delayMs] 곧 다시 시작한다고 알린 뒤 실제로 설치하기까지의 시간
   * @param {{set: (callback: () => void, ms: number) => any, clear: (timer: any) => void}} [options.timers] 타이머 (테스트에서 바꿔 끼운다)
   * @param {(message: string, code: string | undefined, name?: string) => void} [options.log] 시도 기록을 읽거나 쓰지 못해 스스로 설치하지 않게 됐을 때와
   *   한 시간마다의 확인이 오류로 끝났을 때 남길 곳. 짧은 안내문과 오류 코드만 넘긴다 (경로나 운영체제가 준 오류 글은 넘기지 않는다).
   *   한 시간마다의 확인은 오류의 종류 이름(name)도 넘긴다: 코드가 없는 오류(코드의 잘못 등)도 무엇이었는지 알 수 있게
   * @param {number} [options.checkIntervalMs] 켜 둔 동안 새 버전을 다시 확인하는 간격 (startPeriodicChecks, checkIfDue)
   * @param {() => boolean | Promise<boolean>} [options.mayCheck] 켜 둔 동안의 확인을 지금 해도 되는지 (main.js: 자동 업데이트가 켜져 있고,
   *   플레이를 준비하는 중이 아니고, 이번 실행에서 공식 런처를 띄운 적이 없고(officialLaunched), 런처가 띄운 게임도 모든 프로필 폴더의
   *   게임 실행 표지로 아는 게임도 꺼져 있을 때. 표지 파일을 읽어야 해서 Promise 로 답한다)
   * @param {() => number} [options.now] 지금 시각(ms). 잠든 동안도 시간이 가야 해서 벽시계(Date.now)를 쓴다
   */
  constructor({
    supported,
    canInstall,
    unsupportedReason,
    onChange,
    autoInstall = () => false,
    isBusy = () => false,
    attempts = { read: () => null, write: () => {} },
    delayMs = 3000,
    timers = { set: setTimeout, clear: clearTimeout },
    log = () => {},
    checkIntervalMs = 3600000,
    mayCheck = () => true,
    now = Date.now,
  }) {
    this.supported = supported;
    this.canInstall = supported && canInstall;
    this.unsupportedReason = unsupportedReason;
    this.onChange = onChange;
    this.autoInstall = autoInstall;
    this.isBusy = isBusy;
    this.attempts = attempts;
    this.delayMs = delayMs;
    this.timers = timers;
    this.log = log;
    this.checkIntervalMs = checkIntervalMs;
    this.mayCheck = mayCheck;
    this.now = now;
    /** @type {UpdateState} */
    this.state = supported
      ? { status: 'idle', canInstall: this.canInstall }
      : { status: 'unsupported', message: unsupportedReason, canInstall: false };
    /** 사용자가 직접 "지금 확인"을 눌렀는지. 자동 확인에서 난 오류는 조용히 넘긴다. */
    this.manual = false;
    /**
     * 스스로 설치하려고 걸어 둔 타이머. 'installing' 상태에서만 있다.
     * @type {{handle: any} | null}
     */
    this.installTimer = null;
    /**
     * 이번 실행에서 더는 스스로 설치하지 않을 버전: 이미 한 번 시도했거나, 버튼으로 설치를 시작했거나, 시도 기록을 읽거나 쓰지 못했다.
     * @type {string | null}
     */
    this.noRetryVersion = null;
    /** electron-updater 의 autoUpdater. attach() 로 붙이기 전에는 null. */
    this.autoUpdater = null;
    /** 붙이기 전에 온 확인. 여러 번 물었어도 붙인 뒤에 한 번만 나간다. */
    this.waitingCheck = null;
    /** 마지막으로 확인을 청한 때(now 의 값). 한 번도 청하지 않았으면 null. 켜 둔 동안의 확인은 여기서 checkIntervalMs 가 지나야 한다. */
    this.lastCheckAt = null;
    /**
     * 마지막으로 나간 확인이 켜 둔 동안의 확인(checkIfDue)인지. 그 확인이 찾은 새 버전으로는 스스로 다시 시작하지 않는다 (readyState 의 auto 'off').
     * 받는 중이거나 받아 둔 동안에는 새 확인이 나가지 않으므로, 받아 둔 버전을 찾은 확인의 값이 그대로 남는다.
     */
    this.laterCheck = false;
    this.attached = new Promise((resolve) => {
      this.markAttached = resolve;
    });
  }

  /**
   * electron-updater 를 붙인다. 읽는 데 오래 걸려서 런처 창을 보여 준 뒤에 붙인다 (main.js). 기다리던 확인은 이때 나간다.
   * @param {object} autoUpdater electron-updater 의 autoUpdater
   */
  attach(autoUpdater) {
    this.autoUpdater = autoUpdater;
    // 설치할 수 있는 런처에서만 자동으로 내려받는다. 그 밖에는 새 버전이 있다는 것만 확인한다.
    autoUpdater.autoDownload = this.canInstall;
    autoUpdater.autoInstallOnAppQuit = this.canInstall;

    autoUpdater.on('checking-for-update', () => this.set({ status: 'checking' }));
    autoUpdater.on('update-not-available', () => this.set({ status: 'up-to-date', message: '최신 버전을 쓰고 있습니다.' }));
    autoUpdater.on('update-available', (info) => {
      this.set(
        this.canInstall
          ? { status: 'downloading', version: info.version, percent: 0, message: `새 버전 ${info.version} 을 내려받는 중입니다.` }
          : { status: 'available', version: info.version, message: `새 버전 ${info.version} 이 나왔습니다. ${this.unsupportedReason}` },
      );
    });
    autoUpdater.on('download-progress', (progress) => {
      this.set({ status: 'downloading', version: this.state.version, percent: Math.round(progress.percent || 0), message: this.state.message });
    });
    autoUpdater.on('update-downloaded', (info) => {
      this.set(this.readyState(info.version));
      this.reconsider();
    });
    autoUpdater.on('error', (error) => {
      // 자동 확인이 실패한 것(인터넷 없음, 아직 릴리스가 없음 등)은 방해하지 않고 넘어간다.
      if (this.manual) {
        this.set({ status: 'error', message: `업데이트를 확인하지 못했습니다: ${firstLine(error)}` });
      } else {
        this.set({ status: 'idle' });
      }
    });

    this.markAttached();
  }

  set(state) {
    // 'installing' 을 벗어나면 걸어 둔 타이머도 함께 지운다.
    this.cancelInstallTimer();
    this.state = { ...state, canInstall: this.canInstall };
    this.onChange(this.state);
  }

  /**
   * 새 버전이 있는지 확인한다.
   * @param {boolean} manual 사용자가 직접 누른 확인이면 true (실패했을 때 안내문을 보여 준다)
   * @param {boolean} [later] 켜 둔 동안의 확인(checkIfDue)이면 true
   */
  async check(manual, later = false) {
    if (!this.supported) {
      return this.state;
    }

    // 다음 확인까지의 한 시간은 확인을 청한 때부터 센다. 붙이기 전에 청해서 기다리는 확인도 청한 때가 그 확인의 때다.
    this.lastCheckAt = this.now();

    if (!this.autoUpdater) {
      // 하나라도 직접 누른 확인이면 실패를 알려 준다. 붙이기 전(창이 뜬 뒤 1초 안)에 청한 확인은 켜 둔 동안의 확인이 섞여 있어도
      // 켤 때의 확인으로 나간다 (later 를 넘기지 않는다): 그 확인이 찾은 버전은 지금처럼 한가하면 스스로 설치한다.
      this.manual = this.manual || manual;
      this.waitingCheck = this.waitingCheck || this.attached.then(() => this.runCheck(this.manual));
      return this.waitingCheck;
    }

    return this.runCheck(manual, later);
  }

  /** 붙인 electron-updater 로 지금 확인한다. check() 가 부른다. manual 과 later 는 check() 와 같다. */
  async runCheck(manual, later = false) {
    // 이미 받는 중이거나 받아 둔 업데이트가 있으면 다시 확인하지 않는다.
    if (['checking', 'downloading', 'ready', 'installing'].includes(this.state.status)) {
      return this.state;
    }

    this.manual = manual;
    this.laterCheck = later;

    try {
      await this.autoUpdater.checkForUpdates();
    } catch (error) {
      // 오류는 'error' 이벤트로도 오지만, 이벤트 없이 실패하는 경우를 대비해 한 번 더 정리한다.
      if (this.state.status === 'checking') {
        this.set(manual ? { status: 'error', message: `업데이트를 확인하지 못했습니다: ${firstLine(error)}` } : { status: 'idle' });
      }
    }

    return this.state;
  }

  /** 다음 확인까지 남은 시간(ms). 0 이하면 확인할 때가 됐다. 한 번도 청하지 않았으면 0. */
  untilDue() {
    return this.lastCheckAt === null ? 0 : this.lastCheckAt + this.checkIntervalMs - this.now();
  }

  /**
   * 켜 둔 동안의 확인을 할 때가 됐는지: 마지막으로 확인을 청한 뒤 checkIntervalMs 가 지났다. PC 의 시계를 되돌려 남은 시간이
   * checkIntervalMs 보다 길어졌으면(마지막 확인이 앞날이 됐다) 그때까지 기다리지 않고 할 때가 된 것으로 본다.
   * 압축본에서 새 버전이 나왔다고 알린 동안('available')에는 하지 않는다: 실패하면 idle 이 되어 그 알림이 사라진다.
   */
  isDue() {
    const left = this.untilDue();
    return this.state.status !== 'available' && (left <= 0 || left > this.checkIntervalMs);
  }

  /**
   * 켜 둔 동안의 확인: 할 때가 됐고(isDue) 지금 해도 되면(mayCheck) 확인한다.
   * 한 시간마다의 타이머(startPeriodicChecks)와 main.js(런처 창으로 돌아왔을 때)가 부른다. 둘이 함께 와도 한 번만 확인한다:
   * mayCheck 의 답을 기다리는 동안 다른 쪽이 먼저 확인했으면 할 때가 지나갔으므로, 답을 들은 뒤에 한 번 더 본다.
   * 이 확인이 찾은 새 버전으로는 스스로 다시 시작하지 않고(laterCheck), 실패는 켤 때의 확인처럼 알리지 않는다.
   * @returns {Promise<void>} 확인을 청했거나 하지 않기로 정하면 끝난다 (확인이 끝나기를 기다리지는 않는다).
   *   mayCheck 가 실패하면 거절하므로 부르는 곳이 받는다 (타이머는 startPeriodicChecks, 런처 창으로 돌아왔을 때는 main.js)
   */
  async checkIfDue() {
    if (this.isDue() && (await this.mayCheck()) && this.isDue()) {
      this.check(false, true);
    }
  }

  /**
   * 켜 둔 동안 한 시간마다 새 버전을 확인한다. 타이머는 한 번에 하나만, 다음 확인을 할 때에 울리게 건다
   * (그 사이에 런처 창으로 돌아와서 확인했으면 그 확인에서 한 시간 뒤). 울렸는데 확인하지 못했으면(게임 중 등) 한 시간 뒤에 다시 본다.
   * 런처 창을 보여 준 뒤 한 번 부른다 (main.js).
   */
  startPeriodicChecks() {
    const left = this.untilDue();

    this.timers.set(
      // 다음 타이머는 이번 확인을 청한 뒤에 건다 (한 시간은 그때부터 센다). 확인하다 오류가 나도 건다.
      // 오류는 여기서 받는다: setTimeout 은 이 함수가 거절해도 받아 줄 곳이 없다 (처리되지 않은 거절이 된다).
      async () => {
        try {
          await this.checkIfDue();
        } catch (error) {
          this.log('켜 둔 동안의 새 버전 확인을 하지 못했습니다.', error && error.code, error && error.name);
        } finally {
          this.startPeriodicChecks();
        }
      },
      // 시계를 되돌려 남은 시간이 한 시간보다 길어져도 한 시간을 넘게 걸지 않는다 (setTimeout 은 약 24.8일이 넘으면 바로 울린다).
      left > 0 ? Math.min(left, this.checkIntervalMs) : this.checkIntervalMs,
    );
  }

  /**
   * 받아 둔 버전의 'ready' 상태. auto 와 안내문은 지금 조건에 맞춘다.
   * @param {string} version
   * @param {boolean} [restarting] 버튼으로 설치를 시작했는지. 정하지 않으면 지금 상태에 있는 것을 이어 간다.
   *   상태에만 두므로, 설치를 시작하지 못해 'ready' 를 벗어나면(error) 함께 사라진다
   * @returns {UpdateState}
   */
  readyState(version, restarting = this.state.restarting === true && this.state.version === version) {
    let auto = 'waiting';

    if (!this.canInstall || !this.autoInstall() || this.laterCheck) {
      // 켜 둔 동안의 확인이 찾은 버전으로는 런처를 쓰는 도중에 스스로 다시 시작하지 않는다. 버튼을 누르거나 런처를 끌 때 설치된다.
      auto = 'off';
    } else if (this.alreadyAttempted(version)) {
      // 한 번 시도했는데 같은 버전으로 다시 켜졌다. 끝없이 다시 시작하지 않게 버튼에 맡긴다.
      auto = 'failed';
    }

    if (restarting) {
      // 런처가 꺼지는 중이다. 방금 누른 버튼을 누르라고 하지 않는다.
      return { status: 'ready', version, auto, restarting: true, message: restartMessage(version) };
    }

    return { status: 'ready', version, auto, message: READY_MESSAGES[auto](version) };
  }

  /**
   * 이 버전을 스스로 설치하려고 한 적이 있는지. 기록을 믿을 수 없으면(읽거나 쓰지 못함) 한 적이 있는 것으로 본다.
   * 모르는 채로 다시 시작했다가 설치가 끝나지 않으면 켤 때마다 다시 시작하게 되므로, 그럴 바에는 버튼에 맡긴다.
   */
  alreadyAttempted(version) {
    if (this.noRetryVersion === version) {
      return true;
    }

    try {
      return this.attempts.read() === version;
    } catch (error) {
      // 버전을 기억해 둬서, 다시 판단할 때마다 되풀이해서 읽고 남기지 않는다.
      this.noRetryVersion = version;
      this.log('자동 설치를 시도한 기록을 읽지 못해서 스스로 설치하지 않습니다.', error && error.code);
      return true;
    }
  }

  /**
   * 지금 상태에서 스스로 설치할지 다시 판단한다. 런처가 한가해졌을 수 있을 때(요청이나 게임이 끝남)와
   * 자동 업데이트 설정이 바뀌었을 수 있을 때 부른다. 받아 둔 업데이트가 없으면 아무것도 하지 않는다.
   */
  reconsider() {
    const { status, version } = this.state;

    if (status !== 'ready' && status !== 'installing') {
      return;
    }

    const ready = this.readyState(version);

    if (ready.auto === 'waiting' && !this.isBusy()) {
      // 막는 것이 없다. 이미 알리고 타이머가 걸려 있으면 그대로 둔다.
      if (!this.installTimer) {
        this.scheduleInstall(version);
      }

      return;
    }

    if (status !== 'ready' || this.state.auto !== ready.auto) {
      this.set(ready);
    }
  }

  /** 곧 다시 시작한다고 알리고(이미 알렸으면 생략), delayMs 뒤에 설치하도록 타이머를 건다. */
  scheduleInstall(version) {
    if (this.state.status !== 'installing') {
      this.set({ status: 'installing', version, message: restartMessage(version) });
    }

    const timer = { handle: null };
    timer.handle = this.timers.set(() => {
      // 지운 타이머가 뒤늦게 불려도 아무것도 하지 않는다.
      if (this.installTimer !== timer) {
        return;
      }

      this.installTimer = null;

      if (this.isBusy()) {
        // 알린 뒤에 다른 일이 시작됐다 (플레이 준비 등). 그 일이 끝나면 reconsider() 가 다시 불린다.
        this.set(this.readyState(version));
        return;
      }

      // 스스로 하는 시도는 여기서 한 번뿐이다. 아래에서 기록을 적지 못해도, 설치가 시작되지 않아 런처가 그대로 켜져 있어도
      // 이번 실행에서는 이 버전을 다시 시도하지 않는다.
      this.noRetryVersion = version;

      // 설치가 끝나지 않고 같은 버전으로 다시 켜졌을 때 또 다시 시작하지 않게, 시도했다는 것을 먼저 적어 둔다.
      try {
        this.attempts.write(version);
      } catch (error) {
        // 적지 못했으면 다시 시작하지 않는다. 기록이 없으면 다음에 켜졌을 때 이미 시도했다는 것을 알 수 없다.
        this.log('자동 설치를 시도한 기록을 쓰지 못해서 스스로 설치하지 않습니다.', error && error.code);
        this.set(this.readyState(version));
        return;
      }

      this.autoUpdater.quitAndInstall(false, true);
    }, this.delayMs);
    this.installTimer = timer;
  }

  cancelInstallTimer() {
    if (this.installTimer) {
      this.timers.clear(this.installTimer.handle);
      this.installTimer = null;
    }
  }

  /**
   * 받아 둔 업데이트를 지금 설치한다 (런처가 꺼졌다가 새 버전으로 다시 켜진다).
   * 스스로 설치하려고 기다리던 중이면 기다리지 않고 바로 한다.
   */
  install() {
    if (!['ready', 'installing'].includes(this.state.status) || !this.canInstall) {
      return false;
    }

    const { version } = this.state;
    this.cancelInstallTimer();
    // 이번 실행에서는 이 버전을 스스로 다시 설치하지 않는다. quitAndInstall 을 두 번 부르면 electron-updater 는 런처가 꺼질 때
    // 설치 프로그램을 한 번 더 띄운다.
    this.noRetryVersion = version;
    // 런처가 꺼지기까지 화면에는 곧 다시 시작한다고 알린다. 꺼지지 않으면 다시 누를 수 있게 버튼이 보이는 'ready' 로 둔다.
    // quitAndInstall 보다 먼저 알린다: 설치를 시작하지 못하면 그 안에서 바로 error 가 나오고, 그 상태가 이것을 덮어써야 한다.
    this.set(this.readyState(version, true));
    this.autoUpdater.quitAndInstall(false, true);
    return true;
  }
}

/**
 * 스스로 설치를 시도한 버전을 적어 두는 파일. 내용은 { "autoInstallAttempt": "<버전>" }.
 * 런처가 꺼졌다 켜져도 남아 있어야 해서 파일에 둔다.
 *
 * 이 기록이 같은 버전을 되풀이해서 설치하려 드는 것을 막는 유일한 장치다. 그래서 읽거나 쓰지 못한 것을 "시도한 적 없음"으로
 * 넘기지 않고 던진다 (UpdateManager 는 던지면 스스로 설치하지 않는다).
 *
 * @param {string} filePath
 * @returns {{read: () => string | null, write: (version: string) => void}}
 *   read 는 파일이 없거나 내용이 형식에 맞지 않을 때만 null, 그 밖의 파일 오류는 던진다. write 는 쓰지 못하면 던진다
 */
function createAttemptStore(filePath) {
  return {
    read() {
      let text;

      try {
        text = fs.readFileSync(filePath, 'utf8');
      } catch (error) {
        // 파일이 없는 것만 "아직 시도한 적 없음"이다. 권한이 없거나 잠겨 있는 것은 "모름"이다.
        if (error.code === 'ENOENT') {
          return null;
        }

        throw error;
      }

      try {
        const version = JSON.parse(text).autoInstallAttempt;
        return typeof version === 'string' ? version : null;
      } catch {
        // 깨진 내용은 없는 것으로 본다. 다음에 쓸 때 덮어쓴다.
        return null;
      }
    },

    write(version) {
      fs.writeFileSync(filePath, JSON.stringify({ autoInstallAttempt: version }));
    },
  };
}

function firstLine(error) {
  return String((error && error.message) || error).split('\n')[0].slice(0, 200);
}

module.exports = { UpdateManager, createAttemptStore };
