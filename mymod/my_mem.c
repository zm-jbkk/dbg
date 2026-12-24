// my_mem.c —— 最小内核模块骨架
// 第一阶段：只做 加载 / 打印 / 创建设备 / 空 ioctl
// 不碰内存读写，确保链路先跑通
#include <linux/module.h>
#include <linux/kernel.h>
#include <linux/init.h>
#include <linux/fs.h>
#include <linux/cdev.h>
#include <linux/device.h>
#include <linux/uaccess.h>
#include <linux/version.h>

#define DEVICE_NAME "my_mem"
#define CLASS_NAME  "my_mem_class"

static dev_t      my_devt;
static struct class  *my_class;
static struct device *my_device;
static struct cdev    my_cdev;

static int my_open(struct inode *inode, struct file *file)
{
    pr_info("my_mem: open by pid %d\n", current->pid);
    return 0;
}

static int my_release(struct inode *inode, struct file *file)
{
    pr_info("my_mem: release\n");
    return 0;
}

static long my_ioctl(struct file *file, unsigned int cmd, unsigned long arg)
{
    pr_info("my_mem: ioctl cmd=0x%08x arg=0x%lx\n", cmd, arg);
    switch (cmd) {
    case 0:
        pr_info("my_mem: ping OK\n");
        return 0;
    default:
        pr_info("my_mem: unknown cmd\n");
        return -EINVAL;
    }
}

static const struct file_operations my_fops = {
    .owner          = THIS_MODULE,
    .open           = my_open,
    .release        = my_release,
    .unlocked_ioctl = my_ioctl,
};

static int __init my_mem_init(void)
{
    int ret;

    pr_info("my_mem: init start\n");

    ret = alloc_chrdev_region(&my_devt, 0, 1, DEVICE_NAME);
    if (ret < 0) {
        pr_err("my_mem: alloc_chrdev_region failed %d\n", ret);
        return ret;
    }

    cdev_init(&my_cdev, &my_fops);
    my_cdev.owner = THIS_MODULE;
    ret = cdev_add(&my_cdev, my_devt, 1);
    if (ret < 0) {
        pr_err("my_mem: cdev_add failed %d\n", ret);
        goto err_cdev;
    }

#if 0
    my_class = class_create(CLASS_NAME);
#else
    my_class = class_create(THIS_MODULE, CLASS_NAME);
#endif
    if (IS_ERR(my_class)) {
        ret = PTR_ERR(my_class);
        pr_err("my_mem: class_create failed %d\n", ret);
        goto err_class;
    }

    my_device = device_create(my_class, NULL, my_devt, NULL, DEVICE_NAME);
    if (IS_ERR(my_device)) {
        ret = PTR_ERR(my_device);
        pr_err("my_mem: device_create failed %d\n", ret);
        goto err_device;
    }

    pr_info("my_mem: loaded OK, major=%d minor=%d -> /dev/%s\n",
            MAJOR(my_devt), MINOR(my_devt), DEVICE_NAME);
    return 0;

err_device:
    class_destroy(my_class);
err_class:
    cdev_del(&my_cdev);
err_cdev:
    unregister_chrdev_region(my_devt, 1);
    return ret;
}

static void __exit my_mem_exit(void)
{
    device_destroy(my_class, my_devt);
    class_destroy(my_class);
    cdev_del(&my_cdev);
    unregister_chrdev_region(my_devt, 1);
    pr_info("my_mem: unloaded\n");
}

module_init(my_mem_init);
module_exit(my_mem_exit);

MODULE_LICENSE("GPL");
MODULE_AUTHOR("you");
MODULE_DESCRIPTION("minimal char device skeleton");
MODULE_VERSION("0.1");
