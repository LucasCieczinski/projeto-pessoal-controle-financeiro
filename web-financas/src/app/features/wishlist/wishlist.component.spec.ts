import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from '../../core/auth/auth.service';
import { WishlistItem } from '../../core/wishlist/wishlist.models';
import { WishlistService } from '../../core/wishlist/wishlist.service';
import { WishlistComponent } from './wishlist.component';

describe('WishlistComponent', () => {
  const sampleItems: WishlistItem[] = [
    {
      id: 'wish-1',
      nome: 'Cadeira Ergonômica',
      valorEstimado: 1899.9,
      prioridade: 'ALTA',
      status: 'DESEJADO',
      observacao: 'Esperar promoção',
      dataCriacao: '2026-12-01T10:00:00',
    },
    {
      id: 'wish-2',
      nome: 'Fone Bluetooth',
      valorEstimado: 600.1,
      prioridade: 'MEDIA',
      status: 'DESEJADO',
      observacao: null,
      dataCriacao: '2026-12-02T10:00:00',
    },
    {
      id: 'wish-3',
      nome: 'Teclado Mecânico',
      valorEstimado: 500,
      prioridade: 'BAIXA',
      status: 'COMPRADO',
      observacao: null,
      dataCriacao: '2026-11-15T10:00:00',
    },
  ];

  function stubDialogs(page: HTMLElement): void {
    page.querySelectorAll('dialog').forEach((dialog) => {
      Object.defineProperty(dialog, 'showModal', {
        configurable: true,
        value: () => dialog.setAttribute('open', ''),
      });
      Object.defineProperty(dialog, 'close', {
        configurable: true,
        value: () => dialog.removeAttribute('open'),
      });
    });
  }

  it('calcula KPIs em centavos inteiros e filtra por status e prioridade', async () => {
    await TestBed.configureTestingModule({
      imports: [WishlistComponent],
      providers: [
        provideRouter([]),
        {
          provide: WishlistService,
          useValue: {
            listItems: () => of(sampleItems),
          },
        },
        { provide: AuthService, useValue: { logout: () => of(void 0) } },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(WishlistComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;

    expect(component.totalDesiredAmount).toBe(2500);
    expect(component.highPriorityPendingCount).toBe(1);
    expect(component.purchasedCount).toBe(1);
    expect(component.purchasedTotalAmount).toBe(500);

    component.setStatusFilter('COMPRADO');
    fixture.detectChanges();
    expect(component.filteredItems).toHaveLength(1);
    expect(component.filteredItems[0].nome).toBe('Teclado Mecânico');

    component.setStatusFilter('DESEJADO');
    component.setPriorityFilter('ALTA');
    fixture.detectChanges();
    expect(component.filteredItems).toHaveLength(1);
    expect(component.filteredItems[0].nome).toBe('Cadeira Ergonômica');

    component.resetFilters();
    fixture.detectChanges();
    expect(component.filteredItems).toHaveLength(3);
  });

  it('valida formulário, cria novo desejo e edita item existente', async () => {
    const createItem = vi.fn((req) =>
      of({ id: 'wish-new', ...req, dataCriacao: '2026-12-11T12:00:00' }),
    );
    const updateItem = vi.fn((id, req) => of({ id, ...req, dataCriacao: '2026-12-01T10:00:00' }));
    const listItems = vi.fn(() => of(sampleItems));

    await TestBed.configureTestingModule({
      imports: [WishlistComponent],
      providers: [
        provideRouter([]),
        {
          provide: WishlistService,
          useValue: { listItems, createItem, updateItem },
        },
        { provide: AuthService, useValue: {} },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(WishlistComponent);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    stubDialogs(page);

    fixture.componentInstance.openItemEditor();
    fixture.detectChanges();
    fixture.componentInstance.saveItem();
    expect(createItem).not.toHaveBeenCalled();

    fixture.componentInstance.itemForm.setValue({
      nome: 'Monitor 4K',
      valorEstimado: '2.499,90',
      prioridade: 'ALTA',
      status: 'DESEJADO',
      observacao: '  ',
    });
    fixture.componentInstance.saveItem();
    await fixture.whenStable();

    expect(createItem).toHaveBeenCalledWith({
      nome: 'Monitor 4K',
      valorEstimado: 2499.9,
      prioridade: 'ALTA',
      status: 'DESEJADO',
      observacao: null,
    });
    expect(fixture.componentInstance.itemEditorOpen()).toBe(false);
    expect(page.textContent).toContain('Desejo adicionado à lista com sucesso.');

    fixture.componentInstance.openItemEditor(sampleItems[0]);
    fixture.detectChanges();
    expect(fixture.componentInstance.itemForm.controls.valorEstimado.value).toBe('1899,90');
    fixture.componentInstance.itemForm.controls.prioridade.setValue('MEDIA');
    fixture.componentInstance.saveItem();
    await fixture.whenStable();

    expect(updateItem).toHaveBeenCalledWith('wish-1', {
      nome: 'Cadeira Ergonômica',
      valorEstimado: 1899.9,
      prioridade: 'MEDIA',
      status: 'DESEJADO',
      observacao: 'Esperar promoção',
    });
  });

  it('marca desejo como comprado e exclui com confirmação', async () => {
    const markAsPurchased = vi.fn((id: string) =>
      of({
        ...sampleItems[0],
        id,
        status: 'COMPRADO' as const,
      }),
    );
    const deleteItem = vi.fn(() => of(void 0));

    await TestBed.configureTestingModule({
      imports: [WishlistComponent],
      providers: [
        provideRouter([]),
        {
          provide: WishlistService,
          useValue: {
            listItems: () => of(sampleItems),
            markAsPurchased,
            deleteItem,
          },
        },
        { provide: AuthService, useValue: {} },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(WishlistComponent);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    stubDialogs(page);

    fixture.componentInstance.markAsPurchased(sampleItems[0]);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(markAsPurchased).toHaveBeenCalledWith('wish-1');
    expect(fixture.componentInstance.items[0].status).toBe('COMPRADO');
    expect(page.textContent).toContain('"Cadeira Ergonômica" marcado como comprado!');

    fixture.componentInstance.requestDeleteItem(sampleItems[1]);
    fixture.detectChanges();
    expect(fixture.componentInstance.itemDeleteOpen()).toBe(true);
    fixture.componentInstance.deleteItem();
    await fixture.whenStable();
    expect(deleteItem).toHaveBeenCalledWith('wish-2');
    expect(fixture.componentInstance.itemDeleteOpen()).toBe(false);
  });

  it('trata erros HTTP 400, 401 e 0 na listagem, criação e compra', async () => {
    const listItems = vi
      .fn()
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 0 })))
      .mockReturnValue(of(sampleItems));
    const createItem = vi.fn(() =>
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { campos: { valorEstimado: 'Valor estimado inválido.' } },
          }),
      ),
    );
    const markAsPurchased = vi.fn(() => throwError(() => new HttpErrorResponse({ status: 401 })));

    await TestBed.configureTestingModule({
      imports: [WishlistComponent],
      providers: [
        provideRouter([]),
        {
          provide: WishlistService,
          useValue: { listItems, createItem, markAsPurchased },
        },
        { provide: AuthService, useValue: {} },
      ],
    }).compileComponents();

    const router = TestBed.inject(Router);
    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    const fixture = TestBed.createComponent(WishlistComponent);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    stubDialogs(page);

    expect(fixture.componentInstance.loadError).toContain('Confira sua conexão');
    fixture.componentInstance.loadItems();
    fixture.detectChanges();
    expect(fixture.componentInstance.loadError).toBe('');

    fixture.componentInstance.openItemEditor();
    fixture.componentInstance.itemForm.setValue({
      nome: 'Item Teste',
      valorEstimado: '200,00',
      prioridade: 'MEDIA',
      status: 'DESEJADO',
      observacao: '',
    });
    fixture.componentInstance.saveItem();
    await fixture.whenStable();
    expect(fixture.componentInstance.itemSaveError).toBe('Valor estimado inválido.');

    fixture.componentInstance.markAsPurchased(sampleItems[0]);
    await fixture.whenStable();
    expect(navigateSpy).toHaveBeenCalledWith(['/login']);
  });

  it('exibe link Simular compra apontando para /simulador?desejoId apenas em itens DESEJADO', async () => {
    await TestBed.configureTestingModule({
      imports: [WishlistComponent],
      providers: [
        provideRouter([]),
        {
          provide: WishlistService,
          useValue: { listItems: () => of(sampleItems) },
        },
        { provide: AuthService, useValue: {} },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(WishlistComponent);
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;

    const simLink = page.querySelector<HTMLAnchorElement>(
      'a[aria-label="Simular compra de Cadeira Ergonômica"]',
    );
    expect(simLink).toBeTruthy();
    expect(simLink?.getAttribute('href')).toBe('/simulador?desejoId=wish-1');

    const boughtLink = page.querySelector<HTMLAnchorElement>(
      'a[aria-label="Simular compra de Teclado Mecânico"]',
    );
    expect(boughtLink).toBeNull();
  });
});
