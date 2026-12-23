/**
 * Where LightSpeed is on GitHub, as "owner/name". Empty until it is public: links to it stay hidden, and nobody
 * is offered an update of Vibepollo, which would replace LightSpeed.
 */
export const REPOSITORY: string = 'AnhDuck/lightspeed';
/** What LightSpeed was made from. Its licence is ours. */
export const UPSTREAM_URL = 'https://github.com/Nonary/Vibepollo';
export const PROJECT_URL = `https://github.com/${REPOSITORY}`;

/** The texts come from Vibepollo and use its name. Its drivers keep it, because Windows shows them under that name. */
export function withOurName<T>(texts: T): T {
  const ours = JSON.stringify(texts).replace(
    /(?<!"virtual_display_driver_vibeshine_name":")Vibepollo(?! (?:Display Driver|Virtual Gamepad|driver))/g,
    'LightSpeed',
  );
  return JSON.parse(ours) as T;
}
