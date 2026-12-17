

#include "memory/payload_builder.h"

#include <array>
#include <cassert>
#include <cstddef>
#include <cstdio>
#include <cstring>

using namespace lsprivilege;

namespace {
    uint64_t load64(const std::byte *p, size_t off) {
        uint64_t value = 0;
        std::memcpy(&value, p + off, sizeof(value));
        return value;
    }
}

int32_t main(void) {

    std::array<std::byte, 0x50> stamp{};
    for (auto &b : stamp) b = std::byte{0xaa};

    const uintptr_t target = 0xffffff8004a8fa99ULL;
    constexpr uintptr_t value = 0xffffff8004a80000ULL;
    constexpr uintptr_t task = 0xffffff8004b00030ULL;
    constexpr uintptr_t lock = 0xffffff8004c00400ULL;

    assert(memory::encode_sigreturn_waiter(stamp, value, 0, target, task, lock,
                                           0x30, 0x38));
    assert(load64(stamp.data(), 0x00) == value);
    assert(load64(stamp.data(), 0x08) == 0);
    assert(load64(stamp.data(), 0x10) == target);

    assert(load64(stamp.data(), 0x18) == 0);
    assert(load64(stamp.data(), 0x20) == 0);
    assert(load64(stamp.data(), 0x28) == 0);
    assert(load64(stamp.data(), 0x30) == task);
    assert(load64(stamp.data(), 0x38) == lock);
    assert(load64(stamp.data(), 0x40) == 0);
    assert(load64(stamp.data(), 0x48) == 0);

    std::array<std::byte, 0x50> leaf{};
    for (auto &b : leaf) b = std::byte{0xaa};
    const uintptr_t aligned = 0xffffff8004b00000ULL;
    assert(memory::encode_sigreturn_waiter(leaf, aligned - 8, 0, 0, task, lock,
                                           0x30, 0x38));
    assert(load64(leaf.data(), 0x00) == aligned - 8);
    assert(load64(leaf.data(), 0x08) == 0);
    assert(load64(leaf.data(), 0x10) == 0);
    assert(load64(leaf.data(), 0x30) == task);
    assert(load64(leaf.data(), 0x38) == lock);

    std::array<std::byte, 0x40> short_stamp{};
    for (auto &b : short_stamp) b = std::byte{0x5a};
    assert(!memory::encode_sigreturn_waiter(short_stamp, value, 0, target, task,
                                            lock, 0x38, 0x40));
    for (auto b : short_stamp) assert(b == std::byte{0x5a});
    std::array<std::byte, 0x50> misaligned{};
    assert(!memory::encode_sigreturn_waiter(misaligned, value, 0, target, task,
                                            lock, 0x31, 0x38));
    assert(!memory::encode_sigreturn_waiter(misaligned, value, 0, target, task,
                                            lock, 0x30, 0x39));

    puts("sigreturn_waiter_route_test: ok");
    return 0;
}
