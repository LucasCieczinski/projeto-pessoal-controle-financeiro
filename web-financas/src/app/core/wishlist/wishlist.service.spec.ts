import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { WishlistItemRequest } from './wishlist.models';
import { WishlistService } from './wishlist.service';

describe('WishlistService', () => {
  it('gerencia lista de desejos preparando CSRF antes de todas as mutações', () => {
    const ensureCsrf = vi.fn(() => of(void 0));
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { ensureCsrf } },
      ],
    });
    const service = TestBed.inject(WishlistService);
    const http = TestBed.inject(HttpTestingController);

    service.listItems().subscribe();
    const listRequest = http.expectOne(`${environment.apiUrl}/desejos`);
    expect(listRequest.request.method).toBe('GET');
    listRequest.flush([]);
    expect(ensureCsrf).not.toHaveBeenCalled();

    const itemRequest: WishlistItemRequest = {
      nome: 'Cadeira Ergonômica',
      valorEstimado: 1899.9,
      prioridade: 'ALTA',
      status: 'DESEJADO',
      observacao: 'Esperar promoção',
    };
    service.createItem(itemRequest).subscribe();
    expect(ensureCsrf).toHaveBeenCalledTimes(1);
    const createRequest = http.expectOne(`${environment.apiUrl}/desejos`);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual(itemRequest);
    createRequest.flush({ id: 'wish-1', ...itemRequest, dataCriacao: '2026-12-11T10:00:00' });

    service.updateItem('wish-1', { ...itemRequest, prioridade: 'MEDIA' }).subscribe();
    expect(ensureCsrf).toHaveBeenCalledTimes(2);
    const updateRequest = http.expectOne(`${environment.apiUrl}/desejos/wish-1`);
    expect(updateRequest.request.method).toBe('PUT');
    expect(updateRequest.request.body).toEqual({ ...itemRequest, prioridade: 'MEDIA' });
    updateRequest.flush({
      id: 'wish-1',
      ...itemRequest,
      prioridade: 'MEDIA',
      dataCriacao: '2026-12-11T10:00:00',
    });

    service.markAsPurchased('wish-1').subscribe();
    expect(ensureCsrf).toHaveBeenCalledTimes(3);
    const patchRequest = http.expectOne(`${environment.apiUrl}/desejos/wish-1/comprar`);
    expect(patchRequest.request.method).toBe('PATCH');
    expect(patchRequest.request.body).toEqual({});
    patchRequest.flush({
      id: 'wish-1',
      ...itemRequest,
      status: 'COMPRADO',
      dataCriacao: '2026-12-11T10:00:00',
    });

    service.deleteItem('wish-1').subscribe();
    expect(ensureCsrf).toHaveBeenCalledTimes(4);
    const deleteRequest = http.expectOne(`${environment.apiUrl}/desejos/wish-1`);
    expect(deleteRequest.request.method).toBe('DELETE');
    deleteRequest.flush(null);

    http.verify();
  });
});
