package com.simpleshop.service.impl;

import com.simpleshop.common.BizException;
import com.simpleshop.entity.Menu;
import com.simpleshop.mapper.MenuMapper;
import com.simpleshop.mapper.RoleMenuMapper;
import com.simpleshop.service.MenuService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MenuServiceImplTest {

    @Mock
    private MenuMapper menuMapper;

    @Mock
    private RoleMenuMapper roleMenuMapper;

    @InjectMocks
    private MenuServiceImpl menuService;

    @Test
    void createRejectsBlankName() {
        MenuService.MenuForm form = new MenuService.MenuForm();
        form.setPath("/demo");
        assertThrows(BizException.class, () -> menuService.create(form));
    }

    @Test
    void createRejectsMenuWithoutPath() {
        MenuService.MenuForm form = new MenuService.MenuForm();
        form.setName("演示菜单");
        form.setType("MENU");
        assertThrows(BizException.class, () -> menuService.create(form));
    }

    @Test
    void createAssignsDefaults() {
        AtomicReference<Menu> saved = new AtomicReference<>();
        when(menuMapper.insert(any(Menu.class))).thenAnswer(invocation -> {
            Menu menu = invocation.getArgument(0);
            menu.setId(99L);
            saved.set(menu);
            return 1;
        });
        when(menuMapper.selectById(99L)).thenAnswer(invocation -> saved.get());

        MenuService.MenuForm form = new MenuService.MenuForm();
        form.setName("演示菜单");
        form.setType("MENU");
        form.setPath("/demo");

        var result = menuService.create(form);
        Menu created = saved.get();
        assertEquals(0L, created.getParentId());
        assertEquals(1, created.getStatus());
        assertEquals(0, created.getSort());
        assertEquals(99L, result.get("id"));
    }

    @Test
    void deleteRejectsWhenChildrenExist() {
        Menu menu = new Menu();
        menu.setId(1L);
        when(menuMapper.selectById(1L)).thenReturn(menu);
        when(menuMapper.selectCount(any())).thenReturn(1L);

        assertThrows(BizException.class, () -> menuService.delete(1L));
        verify(roleMenuMapper, never()).delete(any());
    }

    @Test
    void updateRejectsSelfAsParent() {
        Menu menu = new Menu();
        menu.setId(5L);
        when(menuMapper.selectById(5L)).thenReturn(menu);

        MenuService.MenuForm form = new MenuService.MenuForm();
        form.setName("角色权限");
        form.setType("MENU");
        form.setPath("/roles");
        form.setParentId(5L);

        assertThrows(BizException.class, () -> menuService.update(5L, form));
    }

    @Test
    void updateRejectsMissingMenu() {
        when(menuMapper.selectById(404L)).thenReturn(null);

        MenuService.MenuForm form = new MenuService.MenuForm();
        form.setName("不存在");
        form.setType("MENU");
        form.setPath("/missing");

        assertThrows(BizException.class, () -> menuService.update(404L, form));
    }
}
