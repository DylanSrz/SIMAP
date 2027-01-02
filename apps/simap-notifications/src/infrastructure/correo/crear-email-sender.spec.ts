import { ConsoleEmailSender } from './console-email-sender';
import { crearEmailSender } from './crear-email-sender';

describe('crearEmailSender', () => {
  it.each(['development', 'test', undefined])(
    'usa la consola en %s',
    (entorno) => {
      expect(crearEmailSender(entorno)).toBeInstanceOf(ConsoleEmailSender);
    },
  );

  it('impide usar la consola en producción', () => {
    expect(() => crearEmailSender('production')).toThrow('Amazon SES');
  });
});
