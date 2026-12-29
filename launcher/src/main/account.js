'use strict';

const fsp = require('node:fs/promises');
const { readJson, writeFileAtomic } = require('./fs-util');
const { LauncherError } = require('./errors');

/** Minecraft 토큰이 이 시간 안에 만료되면 미리 갱신한다. */
const REFRESH_MARGIN_MS = 5 * 60_000;

/**
 * Microsoft 계정 저장소 (userData/account.json: { selected, accounts: [{ name, uuid, refreshToken: { encrypted, clientId? } | null }] }).
 * 계정은 여럿일 수 있고 하나가 선택돼 있다. refresh 토큰은 계정마다 OS 보안 저장소로 암호화해서 디스크에 두고, Minecraft 접근 토큰은 메모리에만 둔다.
 * clientId 는 그 토큰을 받은 앱이다 (토큰은 받은 앱으로만 갱신된다). 우리 앱을 쓰기 전의 로그인에는 없다.
 * 토큰은 화면(renderer)에 넘기지 않고 로그에도 남기지 않는다. 화면은 계정을 id(uuid)로만 가리킨다.
 */
class AccountManager {
  /**
   * @param {{file: string, vault?: {isAvailable: () => boolean, encrypt: (text: string) => Buffer, decrypt: (data: Buffer) => string} | null, auth?: object, now?: () => number}} options
   */
  constructor({ file, vault = null, auth = require('./ms-auth'), now = Date.now }) {
    this.file = file;
    this.vault = vault;
    this.auth = auth;
    this.now = now;
    /**
     * 계정마다 객체 하나 (newAccount). refreshToken 이 비었으면 다시 로그인해야 하는 계정이다 (만료됐거나 저장한 값을 풀 수 없다).
     * 로그아웃하면 객체가 목록에서 빠지고 다시 로그인하면 새 객체로 바뀐다. 그래서 진행 중이던 갱신이 그 전의 객체를 고쳐도 목록과 파일에는 영향이 없다.
     */
    this.accounts = [];
    /** 선택한 계정 (accounts 의 하나). 계정이 없으면 null. */
    this.selected = null;
    this.saving = Promise.resolve();
  }

  async load() {
    const stored = await readJson(this.file, null);
    // 2.5.3 까지는 계정 하나를 그대로 적었다: { name, uuid, refreshToken }
    const entries = stored && Array.isArray(stored.accounts) ? stored.accounts : [stored];
    this.accounts = [];

    for (const entry of entries) {
      if (entry && typeof entry.name === 'string' && typeof entry.uuid === 'string' && entry.uuid && !this.find(entry.uuid)) {
        const { encrypted, clientId } = entry.refreshToken || {};
        this.accounts.push(newAccount(entry.uuid, entry.name, clientId, typeof encrypted === 'string' ? encrypted : '', this.decryptToken(encrypted)));
      }
    }

    this.selected = (stored && this.find(stored.selected)) || this.accounts[0] || null;
    return this;
  }

  find(id) {
    return this.accounts.find(({ uuid }) => uuid === id) || null;
  }

  /** 화면에 넘겨도 되는 값만. loggedIn 은 선택한 계정을 지금 쓸 수 있다는 뜻이고, 만료된 계정도 이름은 넘긴다. */
  publicView() {
    const { selected } = this;
    const loggedIn = Boolean(selected && selected.refreshToken);
    return {
      loggedIn,
      id: selected ? selected.uuid : null,
      name: selected ? selected.name : '',
      ...(selected && !loggedIn && { expired: true }),
      accounts: this.accounts.map(({ uuid, name, refreshToken }) => ({ id: uuid, name, expired: !refreshToken })),
    };
  }

  /** 로그인 창의 결과(openLoginWindow)로 로그인을 끝내고 그 계정을 선택한다. 이미 있는 계정이면 그 자리에서 새 로그인으로 바꾼다. */
  async completeLogin(login) {
    const { accessToken, refreshToken, clientId } = await this.auth.redeemCode(login);
    const minecraft = await this.auth.minecraftLogin(accessToken, this.now());
    const account = newAccount(minecraft.uuid, minecraft.name, clientId);
    const index = this.accounts.findIndex(({ uuid }) => uuid === account.uuid);
    this.accounts.splice(index === -1 ? this.accounts.length : index, 1, account);
    this.selected = account;
    this.keep(account, refreshToken, minecraft);
    await this.save();
    return this.publicView();
  }

  /** 다른 계정으로 바꾼다. 만료된 계정도 선택할 수 있다 (다시 로그인하려고). */
  async select(id) {
    const account = this.find(id);

    if (!account) {
      throw new LauncherError('NO_ACCOUNT', '계정을 찾을 수 없습니다. 다시 선택해 주세요.');
    }

    await this.change({ selected: account });
    return this.publicView();
  }

  /** 계정을 목록에서 뺀다. 선택한 계정이었으면 남은 계정 가운데 쓸 수 있는 첫 계정(없으면 첫 계정)을 선택한다. */
  async logout(id) {
    const account = this.find(id);

    if (account) {
      const accounts = this.accounts.filter((other) => other !== account);
      const selected = this.selected === account ? accounts.find(({ refreshToken }) => refreshToken) || accounts[0] || null : this.selected;
      await this.change({ accounts, selected });
    }

    return this.publicView();
  }

  /**
   * 목록이나 선택을 바꾸고 파일에 쓴다. 쓰지 못하면(다른 프로그램이 파일을 잡고 있는 등) 바꾼 것을 되돌리고 오류를 낸다. 되돌리지 않으면
   * 화면에는 앞 계정이 있는데 게임은 다른 계정으로 켜지고, 로그아웃은 토큰이 파일에 남은 채 목록에서만 빠져서 다시 눌러도 지워지지 않는다.
   */
  async change(next) {
    const before = Object.fromEntries(Object.keys(next).map((name) => [name, this[name]]));
    Object.assign(this, next);

    try {
      await this.save();
    } catch (error) {
      // 쓰는 사이에 다른 계정을 선택했거나 로그인했으면 그것이 마지막 상태다.
      if (this.selected === next.selected) {
        Object.assign(this, before);
      }

      throw error;
    }
  }

  /** 게임 실행에 쓸 유효한 세션 (부른 때 선택한 계정의 것). 만료가 가까우면 갱신하고, 동시에 여러 번 불러도 갱신은 계정마다 한 번만 한다. */
  async session() {
    const account = this.selected;

    if (account && account.refreshToken && (!account.minecraft || account.minecraft.expiresAt <= this.now() + REFRESH_MARGIN_MS)) {
      // refresh 토큰은 쓸 때마다 바뀌므로, 진행 중인 갱신이 있으면 그 결과를 함께 기다린다.
      account.pending = account.pending || this.refresh(account).finally(() => {
        account.pending = null;
      });
      await account.pending.catch((error) => {
        if (this.accounts.includes(account)) {
          throw error;
        }
      });
    }

    // 로그인하지 않았거나, 갱신하는 사이에 그 계정에서 로그아웃했거나 다시 로그인했다.
    if (!account || !account.minecraft || !this.accounts.includes(account)) {
      throw new LauncherError('LOGIN_REQUIRED', 'Microsoft 계정으로 로그인해 주세요.');
    }

    const { accessToken, name, uuid, xuid } = account.minecraft;
    return { accessToken, name, uuid, xuid };
  }

  async refresh(account) {
    try {
      const { accessToken, refreshToken } = await this.auth.refreshTokens(account.refreshToken, account.clientId);
      const minecraft = await this.auth.minecraftLogin(accessToken, this.now());
      this.keep(account, refreshToken, minecraft);
      await this.save();
    } catch (error) {
      if (error && error.code === 'LOGIN_EXPIRED') {
        // 토큰만 지우고 이름은 남긴다. 어느 계정에 다시 로그인해야 하는지 보이고, 다른 계정으로 저절로 바뀌지 않는다.
        Object.assign(account, { encrypted: '', refreshToken: '', minecraft: null });
        await this.save();
      }

      // 옛 앱(clientId 가 없다)의 로그인을 Minecraft 서버가 받지 않으면 기다려도 풀리지 않고, 다시 로그인하면 우리 앱의 로그인이 되어 풀린다.
      // 잠깐의 거절일 수도 있으므로 만료로 보지 않고 방법만 알린다.
      if (!account.clientId && error?.details?.step === 'Minecraft' && error.details.status === 403) {
        throw new LauncherError(
          error.code,
          '예전 방식으로 로그인해 둔 계정이라 Minecraft 서버가 받지 않습니다. "계정 전환"의 "계정 추가"에서 이 계정으로 다시 로그인해 주세요.',
          error.details,
        );
      }

      throw error;
    }
  }

  /** 로그인 서버에서 받은 것을 계정에 적는다. */
  keep(account, refreshToken, minecraft) {
    account.name = minecraft.name;
    account.refreshToken = refreshToken;
    account.minecraft = {
      accessToken: minecraft.accessToken,
      expiresAt: minecraft.expiresAt,
      name: minecraft.name,
      uuid: minecraft.uuid,
      xuid: minecraft.xuid,
    };

    if (this.vault && this.vault.isAvailable()) {
      account.encrypted = this.vault.encrypt(refreshToken).toString('base64');
    }
  }

  /** 목록을 파일에 쓴다. 쓰기는 하나씩 하고 차례가 온 때의 목록을 쓰므로, 겹쳐 불러도 마지막 상태가 남는다. */
  save() {
    const write = async () => {
      // 암호화를 쓸 수 없는 동안 로그인한 계정은 평문으로 쓰지 않고 실행 중에만 유지한다.
      const accounts = this.accounts
        .filter(({ encrypted, refreshToken }) => encrypted || !refreshToken)
        .map(({ name, uuid, encrypted, clientId }) => ({ name, uuid, refreshToken: encrypted ? { encrypted, clientId } : null }));

      if (accounts.length === 0) {
        await fsp.rm(this.file, { force: true });
      } else {
        await writeFileAtomic(this.file, JSON.stringify({ selected: this.selected.uuid, accounts }, null, 2));
      }
    };

    this.saving = this.saving.then(write, write);
    return this.saving;
  }

  /** 저장된 refresh 토큰을 푼다. 형식이 틀렸거나 다른 PC·계정에서 암호화된 값이면 빈 문자열. */
  decryptToken(encrypted) {
    if (typeof encrypted !== 'string' || !this.vault || !this.vault.isAvailable()) {
      return '';
    }

    try {
      const text = this.vault.decrypt(Buffer.from(encrypted, 'base64'));
      return typeof text === 'string' ? text : '';
    } catch {
      return '';
    }
  }
}

/** clientId 는 refresh 토큰을 받은 앱, encrypted 는 파일에 적는 값, minecraft 는 접근 토큰과 게임에 넘기는 값, pending 은 진행 중인 갱신. */
function newAccount(uuid, name, clientId, encrypted = '', refreshToken = '') {
  return { uuid, name, clientId, encrypted, refreshToken, minecraft: null, pending: null };
}

module.exports = { AccountManager, REFRESH_MARGIN_MS };
