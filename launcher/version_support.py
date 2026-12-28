import re


def java_major_for_minecraft(mc_version):
    """Return the minimum Java major version required by a Minecraft version."""
    numbers = tuple(int(part) for part in re.findall(r"\d+", str(mc_version))[:3])
    if not numbers:
        return 8

    # Minecraft 26.x moved to Java 25.
    if numbers[0] >= 26:
        return 25

    if numbers[0] > 1 or (
        numbers[0] == 1 and len(numbers) > 1 and (
            numbers[1] > 20 or (numbers[1] == 20 and len(numbers) > 2 and numbers[2] >= 5)
        )
    ):
        return 21
    if numbers[0] == 1 and len(numbers) > 1 and numbers[1] >= 18:
        return 17
    if numbers[0] == 1 and len(numbers) > 1 and numbers[1] >= 17:
        return 16
    return 8
