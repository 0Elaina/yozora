import { Button } from "@yozora/ui/components/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@yozora/ui/components/dropdown-menu";
import { type LucideIcon, MoreHorizontal } from "lucide-react";
import { Fragment } from "react";
import { Link } from "react-router";

export interface RowPrimaryAction {
  label: string;
  to?: string;
  onClick?: () => void;
  disabled?: boolean;
}

export interface RowMenuAction {
  key: string;
  label: string;
  icon?: LucideIcon;
  to?: string;
  onClick?: () => void;
  disabled?: boolean;
  destructive?: boolean;
  separatorBefore?: boolean;
  title?: string;
}

export interface RowActionsMenuProps {
  primary?: RowPrimaryAction;
  items?: readonly RowMenuAction[];
}

/** 管理端统一表格行尾操作：1 个主操作按钮 +「⋯」下拉收口次要与危险动作 */
export function RowActionsMenu({ primary, items = [] }: RowActionsMenuProps) {
  return (
    <div className="flex items-center justify-end gap-1 whitespace-nowrap">
      {primary &&
        (primary.to ? (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            asChild
            className="h-8 rounded-lg px-2.5 text-sm font-medium text-foreground/85 hover:bg-primary/10 hover:text-primary"
          >
            <Link to={primary.to}>{primary.label}</Link>
          </Button>
        ) : (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            disabled={primary.disabled}
            onClick={primary.onClick}
            className="h-8 rounded-lg px-2.5 text-sm font-medium text-foreground/85 hover:bg-primary/10 hover:text-primary"
          >
            {primary.label}
          </Button>
        ))}

      {items.length > 0 && (
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <Button
              type="button"
              variant="ghost"
              size="icon"
              aria-label="更多操作"
              className="size-8 rounded-lg text-muted-foreground hover:bg-muted hover:text-foreground"
            >
              <MoreHorizontal className="size-4" />
            </Button>
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end" className="w-40">
            {items.map((item) => {
              const Icon = item.icon;
              return (
                <Fragment key={item.key}>
                  {item.separatorBefore && <DropdownMenuSeparator />}
                  {item.to && !item.disabled ? (
                    <DropdownMenuItem asChild>
                      <Link to={item.to}>
                        {Icon && <Icon className="size-4" />}
                        <span>{item.label}</span>
                      </Link>
                    </DropdownMenuItem>
                  ) : (
                    <DropdownMenuItem
                      variant={item.destructive ? "destructive" : "default"}
                      disabled={item.disabled}
                      title={item.title}
                      onClick={item.onClick}
                    >
                      {Icon && <Icon className="size-4" />}
                      <span>{item.label}</span>
                    </DropdownMenuItem>
                  )}
                </Fragment>
              );
            })}
          </DropdownMenuContent>
        </DropdownMenu>
      )}
    </div>
  );
}
