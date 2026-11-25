package com.simpleshop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simpleshop.common.BizException;
import com.simpleshop.entity.Category;
import com.simpleshop.entity.Product;
import com.simpleshop.mapper.CategoryMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.service.AdminCategoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdminCategoryServiceImpl implements AdminCategoryService {

    private static final int MAX_LEVEL = 3;

    private final CategoryMapper categoryMapper;

    private final ProductMapper productMapper;

    public AdminCategoryServiceImpl(CategoryMapper categoryMapper, ProductMapper productMapper) {
        this.categoryMapper = categoryMapper;
        this.productMapper = productMapper;
    }

    @Override
    public List<Map<String, Object>> tree() {
        List<Category> all = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId));
        Map<Long, Map<String, Object>> nodes = new LinkedHashMap<>();
        for (Category category : all) {
            nodes.put(category.getId(), toNode(category));
        }
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Category category : all) {
            Map<String, Object> node = nodes.get(category.getId());
            Map<String, Object> parent = nodes.get(category.getParentId());
            if (category.getParentId() == null || category.getParentId() == 0 || parent == null) {
                roots.add(node);
            } else {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> children =
                        (List<Map<String, Object>>) parent.computeIfAbsent("children", k -> new ArrayList<>());
                children.add(node);
            }
        }
        roots.sort(Comparator.comparing(n -> (Integer) n.get("sort")));
        return roots;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Category create(Category form) {
        if (form == null || !StringUtils.hasText(form.getName())) {
            throw new BizException("请填写分类名称");
        }
        Long parentId = form.getParentId() == null ? 0L : form.getParentId();
        Category parent = null;
        int level = 1;
        if (parentId > 0) {
            parent = categoryMapper.selectById(parentId);
            if (parent == null) {
                throw new BizException("上级分类不存在");
            }
            level = (parent.getLevel() == null ? 1 : parent.getLevel()) + 1;
            if (level > MAX_LEVEL) {
                throw new BizException("分类最多支持三级");
            }
        }
        Category category = new Category();
        category.setParentId(parentId);
        category.setLevel(level);
        category.setPath("/");
        category.setName(form.getName().trim());
        category.setSort(form.getSort() == null ? 0 : form.getSort());
        category.setShowInNav(form.getShowInNav() == null ? 0 : checkFlag(form.getShowInNav(), "前台展示"));
        category.setStatus(checkStatus(form.getStatus()));
        LocalDateTime now = LocalDateTime.now();
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        categoryMapper.insert(category);
        String parentPath = parent == null || parent.getPath() == null || parent.getPath().isEmpty()
                ? "/" : parent.getPath();
        category.setPath(parentPath + category.getId() + "/");
        categoryMapper.updateById(category);
        return categoryMapper.selectById(category.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Category update(Long id, Category form) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException("分类不存在");
        }
        if (form == null) {
            throw new BizException("请填写分类信息");
        }
        if (form.getName() != null) {
            if (!StringUtils.hasText(form.getName())) {
                throw new BizException("请填写分类名称");
            }
            category.setName(form.getName().trim());
        }
        if (form.getSort() != null) {
            category.setSort(form.getSort());
        }
        if (form.getShowInNav() != null) {
            category.setShowInNav(checkFlag(form.getShowInNav(), "前台展示"));
        }
        if (form.getStatus() != null) {
            category.setStatus(checkStatus(form.getStatus()));
        }
        if (form.getParentId() != null && !form.getParentId().equals(category.getParentId())) {
            moveToParent(category, form.getParentId());
        }
        category.setUpdatedAt(LocalDateTime.now());
        categoryMapper.updateById(category);
        return categoryMapper.selectById(id);
    }

    @Override
    public void delete(Long id) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException("分类不存在");
        }
        Long children = categoryMapper.selectCount(new LambdaQueryWrapper<Category>()
                .eq(Category::getParentId, id));
        if (children != null && children > 0) {
            throw new BizException("该分类下还有子分类，不能删除");
        }
        Long productCount = productMapper.selectCount(new LambdaQueryWrapper<Product>()
                .eq(Product::getCategoryId, id));
        if (productCount != null && productCount > 0) {
            throw new BizException("该分类下还有商品，不能删除");
        }
        categoryMapper.deleteById(id);
    }

    private void moveToParent(Category category, Long newParentId) {
        if (newParentId == null || newParentId < 0) {
            throw new BizException("上级分类不正确");
        }
        if (newParentId.equals(category.getId())) {
            throw new BizException("不能选择自己作为上级分类");
        }
        Category parent = null;
        int newLevel = 1;
        String parentPath = "/";
        if (newParentId > 0) {
            parent = categoryMapper.selectById(newParentId);
            if (parent == null) {
                throw new BizException("上级分类不存在");
            }
            if (parent.getPath() != null && parent.getPath().contains("/" + category.getId() + "/")) {
                throw new BizException("不能移动到自己的子分类下");
            }
            newLevel = (parent.getLevel() == null ? 1 : parent.getLevel()) + 1;
            parentPath = parent.getPath() == null || parent.getPath().isEmpty() ? "/" : parent.getPath();
        }
        int oldLevel = category.getLevel() == null ? 1 : category.getLevel();
        String oldPath = category.getPath() == null || category.getPath().isEmpty()
                ? "/" + category.getId() + "/" : category.getPath();

        List<Category> descendants = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .likeRight(Category::getPath, oldPath)
                .ne(Category::getId, category.getId()));
        int maxDepth = descendants.stream()
                .mapToInt(c -> (c.getLevel() == null ? oldLevel : c.getLevel()) - oldLevel)
                .max().orElse(0);
        if (newLevel + maxDepth > MAX_LEVEL) {
            throw new BizException("移动后层级将超过三级，无法保存");
        }

        String newPath = parentPath + category.getId() + "/";
        for (Category child : descendants) {
            String childPath = child.getPath() == null ? "" : child.getPath();
            String suffix = childPath.startsWith(oldPath) ? childPath.substring(oldPath.length()) : "";
            child.setPath(newPath + suffix);
            child.setLevel((child.getLevel() == null ? oldLevel : child.getLevel()) + newLevel - oldLevel);
            child.setUpdatedAt(LocalDateTime.now());
            categoryMapper.updateById(child);
        }
        category.setParentId(newParentId);
        category.setLevel(newLevel);
        category.setPath(newPath);
    }

    private Map<String, Object> toNode(Category category) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("id", category.getId());
        node.put("parentId", category.getParentId());
        node.put("level", category.getLevel());
        node.put("path", category.getPath());
        node.put("name", category.getName());
        node.put("sort", category.getSort());
        node.put("showInNav", category.getShowInNav());
        node.put("status", category.getStatus());
        node.put("createdAt", category.getCreatedAt());
        return node;
    }

    private int checkStatus(Integer status) {
        if (status == null) {
            return 1;
        }
        if (status != 0 && status != 1) {
            throw new BizException("分类状态不正确");
        }
        return status;
    }

    private int checkFlag(Integer flag, String name) {
        if (flag != 0 && flag != 1) {
            throw new BizException(name + "取值不正确");
        }
        return flag;
    }
}
