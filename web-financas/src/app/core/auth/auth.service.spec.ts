import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';

describe('AuthService', () => {
  it('envia a opção de continuar conectado sem armazenar JWT no navegador', () => {
    localStorage.setItem('financas.jwt', 'token-antigo');
    sessionStorage.setItem('financas.jwt', 'token-antigo');
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const service = TestBed.inject(AuthService);
    const requests = TestBed.inject(HttpTestingController);

    service.login({ email: 'ana@teste.com', senha: 'senha123' }, true).subscribe();
    const login = requests.expectOne(`${environment.apiUrl}/auth/login`);
    expect(login.request.body).toEqual({
      email: 'ana@teste.com',
      senha: 'senha123',
      remember: true,
    });
    login.flush(null);
    expect(localStorage.getItem('financas.jwt')).toBeNull();
    expect(sessionStorage.getItem('financas.jwt')).toBeNull();
    requests.verify();
  });

  it('reutiliza o cache de currentUser em memória e limpa ao fazer logout', () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const service = TestBed.inject(AuthService);
    const requests = TestBed.inject(HttpTestingController);

    let firstName = '';
    let secondName = '';
    service.currentUser().subscribe((user) => (firstName = user.nome));
    service.currentUser().subscribe((user) => (secondName = user.nome));

    const userReq = requests.expectOne(`${environment.apiUrl}/users/me`);
    userReq.flush({ id: '1', nome: 'Lucas Peres', email: 'lucas@teste.com' });

    expect(firstName).toBe('Lucas Peres');
    expect(secondName).toBe('Lucas Peres');

    service.logout().subscribe();
    const csrfReq = requests.expectOne(`${environment.apiUrl}/auth/csrf`);
    csrfReq.flush(null);
    const logoutReq = requests.expectOne(`${environment.apiUrl}/auth/logout`);
    logoutReq.flush(null);

    service.currentUser().subscribe();
    requests.expectOne(`${environment.apiUrl}/users/me`).flush({
      id: '1',
      nome: 'Lucas Peres',
      email: 'lucas@teste.com',
    });

    requests.verify();
  });
});
